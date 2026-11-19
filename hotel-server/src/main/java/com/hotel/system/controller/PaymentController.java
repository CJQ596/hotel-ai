package com.hotel.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.entity.Payment;
import com.hotel.system.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/payment")
@Tag(name = "管理员-支付流水")
public class PaymentController {

    @Autowired
    private PaymentService paymentService;

    @RequiresPerm("payment:manage")
    @Operation(summary = "支付流水列表(可按订单号搜索)")
    @GetMapping("/page")
    public R<Page<Payment>> page(PageQuery pageQuery,String orderNo){
        Page<Payment> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Payment> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(orderNo != null, Payment::getOrderNo, orderNo);
        wrapper.orderByDesc(Payment::getCreateTime);
        paymentService.page(page, wrapper);
        return R.success(page);
    }

    @RequiresPerm("payment:manage")
    @Operation(summary = "通过订单号查询支付流水")
    @GetMapping("/getByOrderNo/{orderNo}")
    public R<Payment> getByOrderNo(@PathVariable String orderNo){
        Payment one = paymentService.lambdaQuery()
                .eq(Payment::getOrderNo, orderNo)
                .one();
        return R.success(one);
    }

}
