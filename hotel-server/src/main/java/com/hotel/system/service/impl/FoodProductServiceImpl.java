package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.FoodProduct;
import com.hotel.system.mapper.FoodProductMapper;
import com.hotel.system.service.FoodProductService;
import org.springframework.stereotype.Service;

@Service
public class FoodProductServiceImpl extends ServiceImpl<FoodProductMapper, FoodProduct> implements FoodProductService {
}
