package com.hotel.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hotel.system.common.R;
import com.hotel.system.entity.Hotel;
import com.hotel.system.service.HotelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "用户端-酒店信息")
@RestController
@RequestMapping("/user/hotel")
public class UserHotelController {

    @Autowired
    private HotelService hotelService;

    @Operation(summary = "获取酒店信息")
    @GetMapping
    public R<Hotel> getInfo() {
        LambdaQueryWrapper<Hotel> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Hotel::getStatus, 1).last("limit 1");
        Hotel hotel = hotelService.getOne(wrapper);
        return R.success(hotel);
    }
}
