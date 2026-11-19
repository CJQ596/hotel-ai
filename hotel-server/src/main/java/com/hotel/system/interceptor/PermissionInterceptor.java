package com.hotel.system.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.enums.UserRoleEnum;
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

@Slf4j
@Component
@RequiredArgsConstructor
public class PermissionInterceptor implements HandlerInterceptor {

    private final RoleService roleService;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod hm)) {
            return true;
        }

        RequiresPerm annotation = hm.getMethodAnnotation(RequiresPerm.class);
        if (annotation == null) {
            return true;
        }

        String requiredPerm = annotation.value();
        Long userId = UserContext.getUserId();
        Integer role = UserContext.getRole();

        if (userId == null) {
            writeJson(response, 401, "未登录");
            return false;
        }

        // 超级管理员直接放行
        if (role != null && role.equals(UserRoleEnum.ADMIN.getCode())) {
            return true;
        }

        // 查询用户权限集合
        Set<String> userPerms = roleService.getUserPermKeys(userId);
        if (userPerms.contains(requiredPerm)) {
            return true;
        }

        log.warn("权限拒绝: userId={}, role={}, requiredPerm={}, userPerms={}",
                userId, role, requiredPerm, userPerms);
        writeJson(response, 403, "无操作权限");
        return false;
    }

    private void writeJson(HttpServletResponse response, int code, String message) throws Exception {
        response.setContentType("application/json;charset=UTF-8");
        R<Void> result = R.error(code, message);
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(result));
    }
}
