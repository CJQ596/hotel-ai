package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.xiaoymin.knife4j.core.util.StrUtil;
import com.hotel.system.enums.CustomerCheckInStatus;
import com.hotel.system.entity.HotelCustomer;
import com.hotel.system.mapper.HotelCustomerMapper;
import com.hotel.system.service.HotelCustomerService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class HotelCustomerServiceImpl extends ServiceImpl<HotelCustomerMapper, HotelCustomer>
        implements HotelCustomerService {

    @Override
    public HotelCustomer getCurrentLiveCustomerByRoom(String roomNum) {
        LambdaQueryWrapper<HotelCustomer> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(HotelCustomer::getRoomNum, roomNum)
               .eq(HotelCustomer::getStatus, CustomerCheckInStatus.CHECK_IN.getCode())
               .orderByDesc(HotelCustomer::getCheckInTime)
               .last("limit 1");

        return getOne(wrapper);
    }

    @Override
    public Page<HotelCustomer> pageList(Page<HotelCustomer> page, HotelCustomer hotelCustomer) {
        LambdaQueryWrapper<HotelCustomer> wrapper = new LambdaQueryWrapper<>();
        // 房间号模糊
        wrapper.like(StrUtil.isNotBlank(hotelCustomer.getRoomNum()), HotelCustomer::getRoomNum, hotelCustomer.getRoomNum());
        // 姓名模糊
        wrapper.like(StrUtil.isNotBlank(hotelCustomer.getCustomerName()), HotelCustomer::getCustomerName, hotelCustomer.getCustomerName());
        // 手机号精确/模糊都可以
        wrapper.like(StrUtil.isNotBlank(hotelCustomer.getCustomerPhone()), HotelCustomer::getCustomerPhone, hotelCustomer.getCustomerPhone());
        // 状态精确匹配
        wrapper.eq(hotelCustomer.getStatus() != null, HotelCustomer::getStatus, hotelCustomer.getStatus());
        // 入住时间倒序
        wrapper.orderByDesc(HotelCustomer::getCheckInTime);
        return this.page(page, wrapper);
    }
}
