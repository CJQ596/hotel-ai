package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.User;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.service.UserService;
import org.springframework.stereotype.Service;

@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    @Override
    public User getByPhone(String phone) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getPhone, phone);
        return this.getOne(wrapper);
    }

    /**
     * 登录逻辑
     */
    @Override
    public User login(String phone, String code){
        // TODO
        // 1. 验证码校验(这里默认123456，后面接入Redis再改成真实的)
        if (!"123456".equals(code)){
            throw new BusinessException("验证码错误");
        }

        //2.根据手机号查询用户
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getPhone, phone);
        User user = this.getOne(wrapper);

        //3.用户不存在 -> 自动注册
        if (user == null){
            user = new User();
            user.setPhone(phone);
            user.setUsername("用户" + phone.substring(7));
            user.setStatus(1);
            user.setIsDeleted(0);
            this.save(user);
        }

        //4.返回用户信息
        return user;
    }
}
