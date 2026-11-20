package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;

import com.hotel.system.common.R;
import com.hotel.system.entity.User;
import com.hotel.system.service.UserService;
import com.hotel.system.util.JwtUtil;
import com.hotel.system.util.PasswordUtil;
import com.hotel.system.util.RedisUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Tag(name = "登录认证")
@RestController
public class LoginController {

    @Autowired
    private UserService userService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordUtil passwordUtil;

    @Autowired
    private RedisUtil redisUtil;

    @Operation(summary = "账号密码登录")
    @PostMapping("/api/login")
    public R<Map<String, Object>> login(@RequestParam String phone,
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

        String accessToken = jwtUtil.generateAccessToken(user.getId(), user.getPhone());
        String refreshToken = jwtUtil.generateRefreshToken(user.getId());

        Map<String, Object> data = new HashMap<>();
        data.put("accessToken", accessToken);
        data.put("refreshToken", refreshToken);
        data.put("user", user);
        return R.success(data);
    }

    @Operation(summary = "刷新令牌")
    @PostMapping("/api/token/refresh")
    public R<Map<String, Object>> refresh(@RequestParam String refreshToken) {
        String blackKey = "blacklist:refresh_token:" + refreshToken;
        if (redisUtil.hasKey(blackKey)) {
            throw new BusinessException("refresh_token 已被注销");
        }

        if (!jwtUtil.validateToken(refreshToken)) {
            throw new BusinessException("refresh_token 无效或已过期");
        }

        Long userId = jwtUtil.getUserIdFromToken(refreshToken);
        User user = userService.getById(userId);
        if (user == null || user.getStatus() != 1) {
            throw new BusinessException("用户不存在或已被禁用");
        }

        String newAccessToken = jwtUtil.generateAccessToken(userId, user.getPhone());
        String newRefreshToken = jwtUtil.generateRefreshToken(userId);

        long remainingMs = jwtUtil.getTokenRemainingMillis(refreshToken);
        redisUtil.setWithExpire(blackKey, "1", remainingMs / 1000);

        Map<String, Object> data = new HashMap<>();
        data.put("accessToken", newAccessToken);
        data.put("refreshToken", newRefreshToken);
        return R.success(data);
    }

    @Operation(summary = "退出登录")
    @PostMapping("/api/logout")
    public R<Void> logout(HttpServletRequest request,
                           @RequestParam(required = false) String refreshToken) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String accessToken = header.substring(7).trim();
            if (jwtUtil.validateToken(accessToken)) {
                long remainingMs = jwtUtil.getTokenRemainingMillis(accessToken);
                redisUtil.setWithExpire("blacklist:access_token:" + accessToken, "1", remainingMs / 1000);
            }
        }

        if (refreshToken != null && jwtUtil.validateToken(refreshToken)) {
            long remainingMs = jwtUtil.getTokenRemainingMillis(refreshToken);
            redisUtil.setWithExpire("blacklist:refresh_token:" + refreshToken, "1", remainingMs / 1000);
        }

        return R.success();
    }
}
