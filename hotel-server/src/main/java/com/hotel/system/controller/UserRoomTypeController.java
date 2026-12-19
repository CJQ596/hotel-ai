package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hotel.system.common.R;
import com.hotel.system.entity.Hotel;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomType;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.service.HotelService;
import com.hotel.system.service.RoomInventoryService;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.RoomTypeService;
import com.hotel.system.vo.RoomAvailabilityVO;
import com.hotel.system.vo.RoomTypeDetailVO;
import com.hotel.system.vo.RoomTypeVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Tag(name = "用户端-房型浏览")
@RestController
@RequestMapping("/user/roomType")
public class UserRoomTypeController {

    @Autowired
    private RoomTypeService roomTypeService;

    @Autowired
    private RoomService roomService;

    @Autowired
    private HotelService hotelService;

    @Autowired
    private RoomInventoryService roomInventoryService;

    @Operation(summary = "房型列表（可按出租类型筛选、价格排序；传日期则返回该区间可订量）")
    @GetMapping("/list")
    public R<List<RoomTypeVO>> list(
            @RequestParam(required = false) String rentType,
            @RequestParam(required = false, defaultValue = "price_asc") String sort,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {

        LambdaQueryWrapper<RoomType> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomType::getStatus, 1);

        if (rentType != null && !rentType.isEmpty()) {
            wrapper.eq(RoomType::getRentType, rentType);
        }

        if ("price_desc".equals(sort)) {
            wrapper.orderByDesc(RoomType::getPrice);
        } else {
            wrapper.orderByAsc(RoomType::getPrice);
        }

        List<RoomType> typeList = roomTypeService.list(wrapper);
        List<RoomTypeVO> voList = new ArrayList<>();

        // 批量查酒店名称
        Map<Long, String> hotelNameMap = buildHotelNameMap(typeList);

        // 带日期时按真实日库存算可订量；不带日期时退化为可售房间总数
        boolean byDate = checkIn != null && checkOut != null && checkOut.isAfter(checkIn);
        Map<Long, Integer> remainMap = byDate
                ? roomInventoryService.minRemainBatch(
                        typeList.stream().map(RoomType::getId).collect(Collectors.toList()),
                        checkIn, checkOut)
                : Map.of();

        for (RoomType type : typeList) {
            RoomTypeVO vo = new RoomTypeVO();
            vo.setId(type.getId());
            vo.setHotelId(type.getHotelId());
            vo.setHotelName(hotelNameMap.getOrDefault(type.getHotelId(), ""));
            vo.setTypeName(type.getTypeName());
            vo.setPrice(type.getPrice());
            vo.setArea(type.getArea());
            vo.setBedNum(type.getBedNum());
            vo.setRentType(type.getRentType());
            vo.setCoverImage(type.getCoverImage());
            vo.setIntro(type.getIntro());
            vo.setAvailableCount(byDate
                    ? remainMap.getOrDefault(type.getId(), 0)
                    : roomInventoryService.countSellableRooms(type.getId()));
            voList.add(vo);
        }

        return R.success(voList);
    }

    @Operation(summary = "房型详情（可选日期，返回该区间可订量、房号与逐日库存）")
    @GetMapping("/detail/{id}")
    public R<RoomTypeDetailVO> detail(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        RoomType type = roomTypeService.getById(id);
        if (type == null || type.getStatus() != 1) {
            throw new BusinessException("房型不存在或已下架");
        }

        RoomTypeDetailVO vo = new RoomTypeDetailVO();

        Hotel hotel = hotelService.getById(type.getHotelId());
        vo.setHotelName(hotel != null ? hotel.getName() : "");

        vo.setId(type.getId());
        vo.setHotelId(type.getHotelId());
        vo.setTypeName(type.getTypeName());
        vo.setPrice(type.getPrice());
        vo.setArea(type.getArea());
        vo.setBedNum(type.getBedNum());
        vo.setRentType(type.getRentType());
        vo.setCoverImage(type.getCoverImage());
        vo.setIntro(type.getIntro());

        // 可售房号：仅作容量参考，下单不锁具体房间（room_id 在支付后分配）
        LambdaQueryWrapper<Room> roomWrapper = new LambdaQueryWrapper<>();
        roomWrapper.eq(Room::getRoomTypeId, id)
                .ne(Room::getStatus, RoomStatusEnum.REPAIR.getCode())
                .orderByAsc(Room::getRoomNum);
        List<Room> rooms = roomService.list(roomWrapper);
        vo.setRoomNums(rooms.stream()
                .map(Room::getRoomNum)
                .collect(Collectors.toList()));

        if (checkIn != null && checkOut != null && checkOut.isAfter(checkIn)) {
            RoomAvailabilityVO availability = roomInventoryService.availability(id, checkIn, checkOut);
            vo.setAvailableCount(availability.getMinAvailable());
            vo.setDays(availability.getDays());
        } else {
            vo.setAvailableCount(rooms.size());
        }

        // 评论数和评分暂为 0（Step 10 评论模块完成后回填）
        vo.setCommentCount(0);
        vo.setAvgScore(0.0);

        return R.success(vo);
    }

    @Operation(summary = "查询房型在指定日期区间的逐日库存")
    @GetMapping("/availability")
    public R<RoomAvailabilityVO> availability(
            @RequestParam Long roomTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        RoomType type = roomTypeService.getById(roomTypeId);
        if (type == null || type.getStatus() != 1) {
            throw new BusinessException("房型不存在或已下架");
        }
        return R.success(roomInventoryService.availability(roomTypeId, checkIn, checkOut));
    }

    private Map<Long, String> buildHotelNameMap(List<RoomType> typeList) {
        List<Long> hotelIds = typeList.stream()
                .map(RoomType::getHotelId)
                .distinct()
                .collect(Collectors.toList());
        if (hotelIds.isEmpty()) {
            return Map.of();
        }
        List<Hotel> hotels = hotelService.listByIds(hotelIds);
        return hotels.stream()
                .collect(Collectors.toMap(Hotel::getId, Hotel::getName));
    }
}
