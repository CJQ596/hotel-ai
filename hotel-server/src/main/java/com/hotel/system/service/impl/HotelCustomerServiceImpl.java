package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.xiaoymin.knife4j.core.util.StrUtil;
import com.hotel.system.enums.CustomerCheckInStatus;
import com.hotel.system.entity.HotelCustomer;
import com.hotel.system.mapper.HotelCustomerMapper;
import com.hotel.system.service.HotelCustomerService;
import com.hotel.system.util.ValidateUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 入住顾客业务实现层
 * 简历项目级：严格业务校验 + 事务控制 + 状态枚举管控
 * 业务规则：
 * 1. 同一房间同一时间只能有一条在住记录
 * 2. 已退房记录不可重复入住
 * 3. 退房仅允许在住状态操作
 */
@Service
public class HotelCustomerServiceImpl extends ServiceImpl<HotelCustomerMapper, HotelCustomer>
        implements HotelCustomerService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkIn(HotelCustomer customer) {

        // 身份证格式校验
        String idCard = customer.getCustomerIdCard();
        if (!ValidateUtil.isIdCardValid(idCard)) {
            throw new BusinessException("身份证号格式不合法，请输入18位有效身份证号");
        }

        String phone = customer.getCustomerPhone();
        if (!ValidateUtil.isPhoneValid(phone)) {
            throw new BusinessException("手机号格式不合法");
        }

        String roomNum = customer.getRoomNum();

        // 1. 校验当前房间是否已有在住顾客
        HotelCustomer liveCustomer = getCurrentLiveCustomerByRoom(roomNum);
        if (liveCustomer != null) {
            throw new BusinessException("该房间已有顾客在住，无法重复办理入住");
        }

        // 2. 设置默认在住状态、入住时间
        customer.setStatus(CustomerCheckInStatus.CHECK_IN.getCode());
        customer.setCheckInTime(LocalDateTime.now());
        customer.setCheckOutTime(null);

        // 3. 保存入住记录
        save(customer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkOut(Long id) {
        HotelCustomer customer = getById(id);
        if (customer == null) {
            throw new BusinessException("顾客入住记录不存在");
        }

        // 仅在住状态可退房
        if (!CustomerCheckInStatus.CHECK_IN.getCode().equals(customer.getStatus())) {
            throw new BusinessException("当前状态非在住，无法办理退房");
        }

        // 设置退房时间、状态
        customer.setStatus(CustomerCheckInStatus.CHECK_OUT.getCode());
        customer.setCheckOutTime(LocalDateTime.now());

        updateById(customer);
    }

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