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

/**
 * JWT 登录认证拦截器
 * <p>拦截需要登录的接口，校验请求头中的访问令牌，并将用户身份写入 {@link UserContext}；
 * 在 WebConfig 中注册为第一个拦截器（order=1），认证通过后再交给权限拦截器处理。</p>
 */
@Component
public class JwtTokenInterceptor implements HandlerInterceptor {

    /** JWT 工具：负责令牌解析与有效性校验 */
    @Autowired
    private JwtUtil jwtUtil;

    /** Redis 工具：用于校验令牌黑名单（退出登录后的令牌会被拉黑） */
    @Autowired
    private RedisUtil redisUtil;

    /** JSON 序列化器：用于向响应体直接写出错误 JSON */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * 请求前置处理：完成登录认证
     * 校验通过后将 userId/phone 放入 ThreadLocal，供后续业务代码获取当前登录人
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  目标处理器
     * @return true 表示放行，false 表示已直接写出错误响应并中断请求
     * @throws Exception 写出 JSON 响应时的 IO 异常
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {

        // 1. 放行 CORS 预检请求（浏览器预检不携带认证头）
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        // 2. 放行登录、刷新令牌等白名单接口
        String requestUri = request.getRequestURI();
        if (requestUri.contains("/api/login")
                || requestUri.contains("/api/token/refresh")) {
            return true;
        }

        // 3. 校验 Authorization 请求头，格式须为 "Bearer <token>"
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            writeJson(response, 401, "未登录，请先登录");
            return false;
        }

        // 4. 截取访问令牌并校验非空
        String accessToken = header.substring(7).trim();
        if (accessToken.isEmpty()) {
            writeJson(response, 401, "未登录，请先登录");
            return false;
        }

        // 5. 校验令牌签名与有效期，失效则提示前端用 refreshToken 换取新令牌
        if (!jwtUtil.validateToken(accessToken)) {
            writeJson(response, 40101, "登录已过期，请刷新令牌");
            return false;
        }

        // 6. 校验令牌是否已被拉黑（退出登录时写入 Redis 黑名单，TTL 为令牌剩余有效期）
        if (redisUtil.hasKey("blacklist:access_token:" + accessToken)) {
            writeJson(response, 40101, "登录已失效，请重新登录");
            return false;
        }

        // 7. 解析用户身份并写入 ThreadLocal，供业务层通过 UserContext 获取当前登录人
        Long userId = jwtUtil.getUserIdFromToken(accessToken);
        String phone = jwtUtil.getPhoneFromToken(accessToken);
        UserContext.setUserId(userId);
        UserContext.setPhone(phone);

        return true;
    }

    /**
     * 请求完成后清理 ThreadLocal
     * 防止线程池复用线程时残留上一个请求的用户身份，造成身份串用
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  目标处理器
     * @param ex       请求处理过程中的异常（可能为 null）
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }

    /**
     * 直接向响应体写出 JSON 格式的错误信息
     * 拦截器中无法通过全局异常处理器返回响应，需手动序列化 {@link R} 结果
     *
     * @param response 当前响应
     * @param code     业务状态码（401 未登录 / 40101 令牌失效等）
     * @param message  提示信息
     * @throws Exception 获取 Writer 或序列化时的异常
     */
    private void writeJson(HttpServletResponse response, int code, String message) throws Exception {
        response.setContentType("application/json;charset=UTF-8");
        R<Void> result = R.error(code, message);
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(result));
    }
}
