package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hotel.system.common.R;
import com.hotel.system.entity.Hotel;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomType;
import com.hotel.system.service.HotelService;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.RoomTypeService;
import com.hotel.system.vo.RoomTypeDetailVO;
import com.hotel.system.vo.RoomTypeVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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

    @Operation(summary = "房型列表（可按出租类型筛选、价格排序）")
    @GetMapping("/list")
    public R<List<RoomTypeVO>> list(
            @RequestParam(required = false) String rentType,
            @RequestParam(required = false, defaultValue = "price_asc") String sort) {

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
            vo.setAvailableCount(countAvailableRooms(type.getId()));
            voList.add(vo);
        }

        return R.success(voList);
    }

    @Operation(summary = "房型详情（含空闲房间号、评论数、评分均值）")
    @GetMapping("/detail/{id}")
    public R<RoomTypeDetailVO> detail(@PathVariable Long id) {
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

        LambdaQueryWrapper<Room> roomWrapper = new LambdaQueryWrapper<>();
        roomWrapper.eq(Room::getRoomTypeId, id).eq(Room::getStatus, 1);
        List<Room> availableRooms = roomService.list(roomWrapper);
        vo.setAvailableCount(availableRooms.size());
        vo.setRoomNums(availableRooms.stream()
                .map(Room::getRoomNum)
                .collect(Collectors.toList()));

        // 评论数和评分暂为 0（Step 10 评论模块完成后回填）
        vo.setCommentCount(0);
        vo.setAvgScore(0.0);

        return R.success(vo);
    }

    private int countAvailableRooms(Long roomTypeId) {
        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId).eq(Room::getStatus, 1);
        return (int) roomService.count(wrapper);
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
