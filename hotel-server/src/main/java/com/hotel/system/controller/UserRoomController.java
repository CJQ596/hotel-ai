package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;
import com.hotel.system.service.RoomInventoryService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hotel.system.common.R;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.entity.RoomType;
import com.hotel.system.enums.OrderStatusEnum;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.RoomTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Tag(name = "用户端-房间查询")
@RestController
@RequestMapping("/user/room")
public class UserRoomController {

    @Autowired
    private RoomService roomService;

    @Autowired
    private RoomTypeService roomTypeService;

    @Autowired
    private RoomOrderService roomOrderService;

    @Autowired
    private RoomInventoryService inventory;

    @Operation(summary = "查询房型下可售房间列表（不含维修中）")
    @GetMapping("/available")
    public R<List<Room>> available(@RequestParam Long roomTypeId) {
        RoomType roomType = roomTypeService.getById(roomTypeId);
        if (roomType == null || roomType.getStatus() != 1) {
            throw new BusinessException("房型不存在或已下架");
        }

        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId)
                .ne(Room::getStatus, RoomStatusEnum.REPAIR.getCode())
                .orderByAsc(Room::getRoomNum);

        return R.success(roomService.list(wrapper));
    }

    @Operation(summary = "按日期范围查询未被占用的具体房号")
    @GetMapping("/available/byDate")
    public R<List<Room>> availableByDate(
            @RequestParam Long roomTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {

        RoomType roomType = roomTypeService.getById(roomTypeId);
        if (roomType == null || roomType.getStatus() != 1) {
            throw new BusinessException("房型不存在或已下架");
        }
        int available = inventory.availability(roomTypeId, checkIn, checkOut).getMinAvailable();
        if (available == 0) return R.success(List.of());

        // 已分配房号且与查询区间重叠的订单，其房间视为被占用
        List<RoomOrder> overlapping = roomOrderService.lambdaQuery()
                .select(RoomOrder::getRoomId)
                .eq(RoomOrder::getRoomTypeId, roomTypeId)
                .isNotNull(RoomOrder::getRoomId)
                .notIn(RoomOrder::getOrderStatus,
                        OrderStatusEnum.CANCEL.getCode(), OrderStatusEnum.REFUND.getCode())
                .lt(RoomOrder::getCheckIn, checkOut)
                .gt(RoomOrder::getCheckOut, checkIn)
                .list();
        Set<Long> occupiedIds = overlapping.stream()
                .map(RoomOrder::getRoomId)
                .collect(Collectors.toSet());

        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId)
                .ne(Room::getStatus, RoomStatusEnum.REPAIR.getCode())
                .notIn(!occupiedIds.isEmpty(), Room::getId, occupiedIds)
                .orderByAsc(Room::getRoomNum);

        return R.success(roomService.list(wrapper).stream().limit(available).toList());
    }
}
