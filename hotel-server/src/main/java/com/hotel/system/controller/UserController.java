package com.hotel.system.controller;

import com.hotel.system.common.R;
import com.hotel.system.entity.User;
import com.hotel.system.service.UserService;
import com.hotel.system.util.JwtUtil;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 用户端接口
 */
@RestController
@RequestMapping("/api/user")
@Tag(name = "用户端接口")
public class UserController {

    @Autowired
    private UserService userService;

    @Autowired
    private JwtUtil jwtUtil;

    @PostMapping("/login")
    public R<Map<String, Object>> login(
            @RequestParam String phone,
            @RequestParam String code
    ){
        //1. 登录
        User user = userService.login(phone, code);

        //2. 生成双Token
        String accessToken = jwtUtil.generateAccessToken(user.getId(), user.getPhone(), user.getRole());
        String refreshToken = jwtUtil.generateRefreshToken(user.getId());

        //3. 返回token + 用户信息
        Map<String ,Object> map = new HashMap<>();
        map.put("accessToken", accessToken);
        map.put("refreshToken", refreshToken);
        map.put("user", user);

        return R.success(map);
    }
}
