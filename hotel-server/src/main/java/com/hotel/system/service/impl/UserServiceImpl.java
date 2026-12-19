package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;
import com.hotel.system.util.ValidateUtil;
import org.springframework.beans.factory.annotation.Value;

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

    @Value("${app.demo.enabled:false}")
    private boolean demoEnabled;

    @Value("${app.auth.demo-code:}")
    private String demoCode;

    @Override
    public User login(String phone, String code) {
        if (!demoEnabled || demoCode.isBlank()) throw new BusinessException(403, "验证码演示登录未启用");
        if (!ValidateUtil.isPhoneValid(phone)) throw new BusinessException("手机号格式错误");
        if (!demoCode.equals(code)) throw new BusinessException("验证码错误");
        User user = getByPhone(phone);
        if (user == null) {
            user = new User();
            user.setPhone(phone);
            user.setUsername("用户" + phone.substring(7));
            user.setStatus(1);
            user.setIsDeleted(0);
            save(user);
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) throw new BusinessException(403, "账号不可用");
        return user;
    }
}
