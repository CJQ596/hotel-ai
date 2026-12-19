package com.hotel.system.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.service.RoleService;
import com.hotel.system.util.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * 接口权限校验拦截器
 * <p>在 JWT 认证通过后执行（WebConfig 中 order=2），校验方法上 {@link RequiresPerm}
 * 声明的权限是否包含在用户所有角色拥有的权限集合中；未标注该注解的方法直接放行。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PermissionInterceptor implements HandlerInterceptor {

    /** 角色服务：用于查询用户聚合后的权限 key 集合 */
    private final RoleService roleService;

    /** JSON 序列化器：用于向响应体直接写出错误 JSON */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * 请求前置处理：完成接口权限校验
     * 仅对标注了 {@link RequiresPerm} 的 Controller 方法生效，其余请求直接放行
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  目标处理器
     * @return true 表示有权限放行，false 表示已直接写出错误响应并中断请求
     * @throws Exception 写出 JSON 响应时的 IO 异常
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        // 1. 非 Controller 方法（如静态资源）直接放行
        if (!(handler instanceof HandlerMethod hm)) {
            return true;
        }

        // 2. 方法未标注 @RequiresPerm，说明无需权限校验，直接放行
        RequiresPerm annotation = hm.getMethodAnnotation(RequiresPerm.class);
        if (annotation == null) {
            return true;
        }

        // 3. 获取注解声明的权限 key 与当前登录用户ID（由 JWT 拦截器写入 ThreadLocal）
        String requiredPerm = annotation.value();
        Long userId = UserContext.getUserId();

        if (userId == null) {
            writeJson(response, 401, "未登录");
            return false;
        }

        // 4. 查询用户权限集合（聚合其所有角色的权限 key）
        Set<String> userPerms = roleService.getUserPermKeys(userId);
        if (userPerms.contains(requiredPerm)) {
            return true;
        }

        // 5. 权限不足：记录日志便于排查，并返回 403
        log.warn("权限拒绝: userId={}, requiredPerm={}, userPerms={}",
                userId, requiredPerm, userPerms);
        writeJson(response, 403, "无操作权限");
        return false;
    }

    /**
     * 直接向响应体写出 JSON 格式的错误信息
     * 拦截器中无法通过全局异常处理器返回响应，需手动序列化 {@link R} 结果
     *
     * @param response 当前响应
     * @param code     业务状态码（401 未登录 / 403 无权限）
     * @param message  提示信息
     * @throws Exception 获取 Writer 或序列化时的异常
     */
    private void writeJson(HttpServletResponse response, int code, String message) throws Exception {
        response.setContentType("application/json;charset=UTF-8");
        R<Void> result = R.error(code, message);
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(result));
    }
}
