package com.hotel.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.entity.Room;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.service.RoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/room")
@Tag(name = "管理员-房间管理")
public class RoomController {

    @Autowired
    private RoomService roomService;

    @Autowired
    private RoomOrderService roomOrderService;

    @RequiresPerm("room:manage")
    @Operation(summary = "分页获取房间列表")
    @GetMapping("/page")
    public R<Page<Room>> page(
            PageQuery pageQuery,
            @RequestParam(required = false) String roomNum,
            @RequestParam(required = false) Integer floor,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long roomTypeId
            ){
        Page<Room> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();

        wrapper.like(roomNum != null, Room::getRoomNum, roomNum);
        wrapper.eq(floor != null, Room::getFloor, floor);
        wrapper.eq(status != null, Room::getStatus, status);
        wrapper.eq(roomTypeId != null, Room::getRoomTypeId, roomTypeId);

        Page<Room> result = roomService.page(page,wrapper);
        return R.success(result);
    }

    @RequiresPerm("room:manage")
    @Operation(summary = "新增房间")
    @PostMapping("/save")
    public R<Void> save(@RequestBody Room room){
        roomService.save(room);
        // 容量变化后重算日库存 total，前台「可订 N 间」随之更新
        roomOrderService.initRoomStock(room.getRoomTypeId());
        return R.success();
    }

    @RequiresPerm("room:manage")
    @Operation(summary = "修改房间")
    @PutMapping("/update")
    public R<Void> update(@RequestBody Room room){
        Room old = roomService.getById(room.getId());
        roomService.updateById(room);
        if (old != null && !old.getRoomTypeId().equals(room.getRoomTypeId())) {
            roomOrderService.initRoomStock(old.getRoomTypeId());
        }
        roomOrderService.initRoomStock(room.getRoomTypeId());
        return R.success();
    }

    @RequiresPerm("room:manage")
    @Operation(summary = "删除房间")
    @DeleteMapping("/delete/{id}")
    public R<Void> delete(@PathVariable Long id){
        Room room = roomService.getById(id);
        roomService.removeById(id);
        if (room != null) {
            roomOrderService.initRoomStock(room.getRoomTypeId());
        }
        return R.success();
    }

    @RequiresPerm("room:manage")
    @Operation(summary = "批量删除房间")
    @DeleteMapping("/batchDelete")
    public R<Void> delete(@RequestBody List<Long> ids){
        List<Long> typeIds = roomService.listByIds(ids).stream()
                .map(Room::getRoomTypeId)
                .distinct()
                .collect(java.util.stream.Collectors.toList());
        roomService.removeByIds(ids);
        typeIds.forEach(roomOrderService::initRoomStock);
        return R.success();
    }

    @Operation(summary = "通过房间类型id查询房间")
    @GetMapping("/list/byTypeId")
    public R<List<Room>> listByTypeId(Long roomTypeId){
        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId);
        List<Room> list = roomService.list(wrapper);
        return R.success(list);
    }
}
