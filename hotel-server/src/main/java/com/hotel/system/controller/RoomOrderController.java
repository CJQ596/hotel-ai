package com.hotel.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.service.RoomOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/admin/roomOrder")
@Tag(name = "管理员-房间订单管理")
public class RoomOrderController {

    @Autowired
    private RoomOrderService roomOrderService;

    @RequiresPerm("order:manage")
    @Operation(summary = "订单高级条件分页查询")
    @GetMapping("/page")
    public R<Page<RoomOrder>> page(
            PageQuery pageQuery,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) Long roomTypeId,
            @RequestParam(required = false) Integer status,
            @DateTimeFormat(pattern = "yyyy-MM-dd") @RequestParam(required = false) LocalDate checkInStart,
            @DateTimeFormat(pattern = "yyyy-MM-dd") @RequestParam(required = false) LocalDate checkInEnd,
            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") @RequestParam(required = false) LocalDateTime createTimeStart,
            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") @RequestParam(required = false) LocalDateTime createTimeEnd
    ) {
        Page<RoomOrder> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();

        wrapper.like(orderNo != null, RoomOrder::getOrderNo, orderNo);
        wrapper.eq(roomTypeId != null, RoomOrder::getRoomTypeId, roomTypeId);
        wrapper.eq(status != null, RoomOrder::getOrderStatus, status);
        wrapper.ge(checkInStart != null, RoomOrder::getCheckIn, checkInStart);
        wrapper.le(checkInEnd != null, RoomOrder::getCheckIn, checkInEnd);
        wrapper.ge(createTimeStart != null, RoomOrder::getCreateTime, createTimeStart);
        wrapper.le(createTimeEnd != null, RoomOrder::getCreateTime, createTimeEnd);
        wrapper.orderByDesc(RoomOrder::getCreateTime);

        Page<RoomOrder> pageResult = roomOrderService.page(page, wrapper);
        return R.success(pageResult);
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "获取订单详情")
    @GetMapping("/getById/{id}")
    public R<RoomOrder> getById(@PathVariable Long id) {
        RoomOrder roomOrder = roomOrderService.getById(id);
        return R.success(roomOrder);
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "创建订单（线下手工录入）")
    @PostMapping("/save")
    public R<Void> save(@RequestBody RoomOrder roomOrder) {
        roomOrder.setCreateTime(LocalDateTime.now());
        roomOrder.setUpdateTime(LocalDateTime.now());
        roomOrderService.save(roomOrder);
        return R.success();
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "后台编辑订单信息")
    @PutMapping("/update")
    public R<Void> update(@RequestBody RoomOrder roomOrder) {
        roomOrderService.updateById(roomOrder);
        return R.success();
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "单个订单作废/删除")
    @DeleteMapping("/delete/{id}")
    public R<Void> delete(@PathVariable Long id) {
        roomOrderService.removeById(id);
        return R.success();
    }

    @LogRecord("模拟订单支付")
    @RequiresPerm("order:manage")
    @Operation(summary = "模拟订单支付")
    @PostMapping("/pay/{orderId}")
    public R<Void> pay(@PathVariable Long orderId) {
        roomOrderService.payOrder(orderId);
        return R.success();
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "取消订单")
    @PostMapping("/cancel/{orderId}")
    public R<Void> cancel(@PathVariable Long orderId) {
        roomOrderService.cancelOrder(orderId);
        return R.success();
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "前台办理入住")
    @PostMapping("/checkIn/{orderId}")
    public R<Void> checkIn(@PathVariable Long orderId) {
        roomOrderService.checkInOrder(orderId);
        return R.success();
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "退房完结订单")
    @PostMapping("/finish/{orderId}")
    public R<Void> finish(@PathVariable Long orderId) {
        roomOrderService.finishOrder(orderId);
        return R.success();
    }
}