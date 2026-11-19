package com.hotel.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.entity.Hotel;
import com.hotel.system.service.HotelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/hotel")
@Tag(name = "管理员-酒店信息管理")
public class HotelController {

    @Autowired
    private HotelService hotelService;

    @RequiresPerm("hotel:manage")
    @Operation(summary = "获取酒店信息")
    @GetMapping("/getInfo")
    public R<Hotel> getInfo(){
        LambdaQueryWrapper<Hotel> wrapper = new LambdaQueryWrapper<>();
        wrapper.last("limit 1");
        Hotel hotel = hotelService.getOne(wrapper);
        return R.success(hotel);
    }

    @RequiresPerm("hotel:manage")
    @Operation(summary = "新增酒店信息")
    @PostMapping("/save")
    public R<Void> save(@RequestBody Hotel hotel){
        hotelService.save(hotel);
        return R.success();
    }

    @RequiresPerm("hotel:manage")
    @Operation(summary = "更新酒店信息")
    @PostMapping("/update")
    public R<Void> update(@RequestBody Hotel hotel){
        hotelService.updateById(hotel);
        return R.success();
    }

}
