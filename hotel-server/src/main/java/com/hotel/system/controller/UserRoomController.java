package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hotel.system.common.R;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomType;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.RoomTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "用户端-房间查询")
@RestController
@RequestMapping("/user/room")
public class UserRoomController {

    @Autowired
    private RoomService roomService;

    @Autowired
    private RoomTypeService roomTypeService;

    @Operation(summary = "查询房型下可用房间列表")
    @GetMapping("/available")
    public R<List<Room>> available(@RequestParam Long roomTypeId) {
        RoomType roomType = roomTypeService.getById(roomTypeId);
        if (roomType == null || roomType.getStatus() != 1) {
            throw new BusinessException("房型不存在或已下架");
        }

        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId)
                .eq(Room::getStatus, 1)
                .orderByAsc(Room::getRoomNum);

        List<Room> list = roomService.list(wrapper);
        return R.success(list);
    }

    @Operation(summary = "按日期范围查询可用房间（预留，Step 7 订单模块完善）")
    @GetMapping("/available/byDate")
    public R<List<Room>> availableByDate(
            @RequestParam Long roomTypeId,
            @RequestParam String checkIn,
            @RequestParam String checkOut) {

        RoomType roomType = roomTypeService.getById(roomTypeId);
        if (roomType == null || roomType.getStatus() != 1) {
            throw new BusinessException("房型不存在或已下架");
        }

        // Step 7 完成后：排除 room_order 中已占用房间
        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId)
                .eq(Room::getStatus, 1)
                .orderByAsc(Room::getRoomNum);

        List<Room> list = roomService.list(wrapper);
        return R.success(list);
    }
}
