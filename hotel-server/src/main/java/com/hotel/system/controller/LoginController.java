package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;

import com.hotel.system.common.R;
import com.hotel.system.entity.User;
import com.hotel.system.service.UserService;
import com.hotel.system.service.SessionService;
import com.hotel.system.service.SessionService.Login;
import com.hotel.system.util.PasswordUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "登录认证")
@RestController
@RequiredArgsConstructor
public class LoginController {
    private final UserService userService;
    private final PasswordUtil passwordUtil;
    private final SessionService sessions;

    @PostMapping("/api/user/login")
    public R<Login> loginByCode(@RequestParam String phone, @RequestParam String code) {
        return R.success(sessions.login(userService.login(phone, code)));
    }

    @Operation(summary = "账号密码登录")
    @PostMapping("/api/login")
    public R<Login> login(@RequestParam String phone,
                                         @RequestParam String password) {
        User user = userService.getByPhone(phone);
        if (user == null) {
            throw new BusinessException("账号不存在");
        }
        if (user.getStatus() != 1) {
            throw new BusinessException("账号已被禁用");
        }
        if (user.getPassword() == null
                || user.getPasswordSet() == null
                || user.getPasswordSet() != 1) {
            throw new BusinessException("请先设置密码");
        }
        if (!passwordUtil.matches(password, user.getPassword())) {
            throw new BusinessException("密码错误");
        }

        return R.success(sessions.login(user));
    }

    @PostMapping("/api/token/refresh")
    public R<Login> refresh(@RequestParam String refreshToken) {
        return R.success(sessions.refresh(refreshToken));
    }

    @PostMapping("/api/logout")
    public R<Void> logout(@RequestHeader("Authorization") String bearer) {
        sessions.logout(bearer.substring(7).trim());
        return R.success();
    }
}
