package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import com.hotel.system.annotation.LogRecord;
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

    @RequiresPerm("customer:manage")
    @Operation(summary = "办理入住")
    @LogRecord("办理入住")
    @PostMapping("/checkIn")  // 这里也必须是 PostMapping，不是 Get
    public R checkIn(@RequestBody HotelCustomer hotelCustomer) {
        hotelCustomerService.checkIn(hotelCustomer);
        return R.success("入住成功");
    }

    @RequiresPerm("customer:manage")
    @Operation(summary = "办理退房")
    @LogRecord("办理退房")
    @PostMapping("/checkOut/{id}")
    public R checkOut(@PathVariable Long id) {
        hotelCustomerService.checkOut(id);
        return R.success("退房成功");
    }

    /**
     * 分页条件查询
     * 完全沿用你项目统一写法 + 支持条件查询
     */
    @RequiresPerm("customer:manage")
    @Operation(summary = "顾客分页条件查询")
    @GetMapping("/page")
    public R page(PageQuery pageQuery, HotelCustomer hotelCustomer) {
        Page<HotelCustomer> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        return R.success(hotelCustomerService.pageList(page, hotelCustomer));
    }
}