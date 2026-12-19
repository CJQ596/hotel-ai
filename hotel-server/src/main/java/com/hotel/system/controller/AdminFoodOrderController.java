package com.hotel.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.entity.FoodOrder;
import com.hotel.system.enums.FoodOrderStatus;
import com.hotel.system.service.FoodOrderService;
import com.hotel.system.vo.FoodOrderDetailVO;
import com.hotel.system.vo.FoodOrderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/foodOrder")
@Tag(name = "管理员-点餐订单管理")
public class AdminFoodOrderController {

    @Autowired
    private FoodOrderService foodOrderService;

    @RequiresPerm("order:manage")
    @Operation(summary = "订单分页列表")
    @GetMapping("/page")
    public R<Page<FoodOrderVO>> page(PageQuery pageQuery,
                                      @RequestParam(required = false) Integer orderStatus) {
        Page<FoodOrder> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<FoodOrder> wrapper = new LambdaQueryWrapper<>();
        if (orderStatus != null) {
            wrapper.eq(FoodOrder::getOrderStatus, orderStatus);
        }
        wrapper.orderByDesc(FoodOrder::getCreateTime);
        foodOrderService.page(page, wrapper);

        Page<FoodOrderVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(page.getRecords().stream().map(order -> {
            FoodOrderVO vo = new FoodOrderVO();
            vo.setId(order.getId());
            vo.setOrderNo(order.getOrderNo());
            vo.setRoomNum(order.getRoomNum());
            vo.setCustomerName(order.getCustomerName());
            vo.setCustomerPhone(order.getCustomerPhone());
            vo.setTotalPrice(order.getTotalPrice());
            vo.setPayPrice(order.getPayPrice());
            vo.setPayStatus(order.getPayStatus());
            vo.setPayStatusDesc(order.getPayStatus() == 1 ? "已支付" : "未支付");
            vo.setOrderStatus(order.getOrderStatus());
            vo.setOrderStatusDesc(FoodOrderStatus.getDescByCode(order.getOrderStatus()));
            vo.setDeliveryTime(order.getEstimateMinutes());
            vo.setCreateTime(order.getCreateTime());
            return vo;
        }).toList());
        return R.success(voPage);
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "订单详情")
    @GetMapping("/detail/{id}")
    public R<FoodOrderDetailVO> detail(@PathVariable Long id) {
        FoodOrderDetailVO vo = foodOrderService.getOrderDetail(id);
        return R.success(vo);
    }

    @LogRecord("商家接单")
    @RequiresPerm("order:manage")
    @Operation(summary = "商家接单")
    @PostMapping("/accept/{id}")
    public R<Void> accept(@PathVariable Long id) {
        foodOrderService.acceptOrder(id);
        return R.success();
    }

    @LogRecord("标记已送达")
    @RequiresPerm("order:manage")
    @Operation(summary = "标记订单已送达")
    @PostMapping("/finish/{id}")
    public R<Void> finish(@PathVariable Long id) {
        foodOrderService.finishOrder(id);
        return R.success();
    }
}
