package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.HotelCustomer;
import org.apache.ibatis.annotations.Mapper;

/**
 * 入住顾客Mapper
 */
@Mapper
public interface HotelCustomerMapper extends BaseMapper<HotelCustomer> {
}