package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.entity.User;

public interface UserService extends IService<User> {

    User login(String phone, String code);

    User getByPhone(String phone);
}
