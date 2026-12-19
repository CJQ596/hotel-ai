package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import com.hotel.system.booking.Guest;
import com.hotel.system.booking.StayService;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.common.BusinessException;
import java.util.List;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.entity.HotelCustomer;
import com.hotel.system.service.HotelCustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;


@Tag(name = "入住顾客管理")
@RestController
@RequestMapping("/hotel/customer")
public class HotelCustomerController {

    @Autowired
    private HotelCustomerService hotelCustomerService;

    @Autowired
    private StayService stays;
    @Autowired
    private RoomOrderService orders;

    private Long orderId(String number) {
        RoomOrder order = orders.lambdaQuery().eq(RoomOrder::getOrderNo, number).one();
        if (order == null) throw new BusinessException(404, "订单不存在");
        return order.getId();
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "按订单号登记单人入住，自动分房")
    @PostMapping("/checkIn")
    public R<Void> checkIn(@RequestBody HotelCustomer customer) {
        stays.checkIn(orderId(customer.getOrderNo()), List.of(new Guest(customer.getCustomerName(),
                customer.getCustomerPhone(), customer.getCustomerIdCard())));
        return R.success();
    }

    @RequiresPerm("order:manage")
    @Operation(summary = "按住客记录办理整单退房")
    @PostMapping("/checkOut/{id}")
    public R<Void> checkOut(@PathVariable Long id) {
        HotelCustomer customer = hotelCustomerService.getById(id);
        if (customer == null) throw new BusinessException(404, "入住记录不存在");
        stays.finish(orderId(customer.getOrderNo()));
        return R.success();
    }

    @RequiresPerm("customer:manage")
    @Operation(summary = "顾客分页条件查询")
    @GetMapping("/page")
    public R page(PageQuery pageQuery, HotelCustomer hotelCustomer) {
        Page<HotelCustomer> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        return R.success(hotelCustomerService.pageList(page, hotelCustomer));
    }
}
