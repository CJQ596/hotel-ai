package com.hotel.system.config;

import com.hotel.system.interceptor.JwtTokenInterceptor;
import com.hotel.system.interceptor.PermissionInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 全局配置
 * 注册拦截器链：JWT认证 → 权限校验
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private JwtTokenInterceptor jwtTokenInterceptor;

    @Autowired
    private PermissionInterceptor permissionInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtTokenInterceptor).addPathPatterns("/**")
                .excludePathPatterns("/api/login", "/api/token/refresh", "/api/user/login",
                        "/api/file/download/**", "/user/hotel", "/user/roomType/list",
                        "/user/roomType/detail/{id}", "/user/roomType/availability",
                        "/doc.html", "/webjars/**", "/swagger-resources/**", "/v3/api-docs/**", "/v3/api-docs.yaml")
                .order(1);
        registry.addInterceptor(permissionInterceptor).addPathPatterns("/**").order(2);
    }

    @Override
    public void addCorsMappings(org.springframework.web.servlet.config.annotation.CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("http://localhost:5173", "http://127.0.0.1:5173", "http://localhost:5174", "http://127.0.0.1:5174",
                        "http://localhost:5175", "http://127.0.0.1:5175")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
