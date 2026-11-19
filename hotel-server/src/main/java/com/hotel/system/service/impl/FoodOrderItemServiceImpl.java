package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.FoodOrderItem;
import com.hotel.system.mapper.FoodOrderItemMapper;
import com.hotel.system.service.FoodOrderItemService;
import org.springframework.stereotype.Service;

@Service
public class FoodOrderItemServiceImpl extends ServiceImpl<FoodOrderItemMapper, FoodOrderItem> implements FoodOrderItemService {
}