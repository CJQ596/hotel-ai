package com.hotel.system.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotel.system.common.R;
import com.hotel.system.util.JwtUtil;
import com.hotel.system.util.RedisUtil;
import com.hotel.system.util.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class JwtTokenInterceptor implements HandlerInterceptor {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private RedisUtil redisUtil;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String requestUri = request.getRequestURI();
        if (requestUri.contains("/api/login")
                || requestUri.contains("/api/token/refresh")) {
            return true;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            writeJson(response, 401, "未登录，请先登录");
            return false;
        }

        String accessToken = header.substring(7).trim();
        if (accessToken.isEmpty()) {
            writeJson(response, 401, "未登录，请先登录");
            return false;
        }

        if (!jwtUtil.validateToken(accessToken)) {
            writeJson(response, 40101, "登录已过期，请刷新令牌");
            return false;
        }

        if (redisUtil.hasKey("blacklist:access_token:" + accessToken)) {
            writeJson(response, 40101, "登录已失效，请重新登录");
            return false;
        }

        Long userId = jwtUtil.getUserIdFromToken(accessToken);
        String phone = jwtUtil.getPhoneFromToken(accessToken);
        UserContext.setUserId(userId);
        UserContext.setPhone(phone);

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }

    private void writeJson(HttpServletResponse response, int code, String message) throws Exception {
        response.setContentType("application/json;charset=UTF-8");
        R<Void> result = R.error(code, message);
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(result));
    }
}
