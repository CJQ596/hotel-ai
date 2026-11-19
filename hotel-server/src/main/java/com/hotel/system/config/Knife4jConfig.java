package com.hotel.system.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j 接口文档配置（Swagger 增强版，适配 SpringBoot3）
 * @Configuration: 表明这是一个配置类
 */
@Configuration
public class Knife4jConfig {

    /**
     * 配置接口文档基础信息
     * 相当于文档的“封面”
     */
    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        // 文档标题
                        .title("智能酒店管理系统接口文档")
                        // 描述
                        .description("酒店预订、点餐、权限管理、AI服务")
                        // 版本
                        .version("v1.0")
                        // 联系人信息
                        .contact(new Contact()
                                .name("JossanNine")
                                .email("3084418590@qq.com")
                        )
                );
    }

    /**
     * 分组配置：扫描所有接口
     * 告诉 Knife4j：去哪个包下找接口
     */
    @Bean
    public GroupedOpenApi groupedOpenApi() {
        return GroupedOpenApi.builder()
                // 分组名称
                .group("全部接口")
                // 扫描的controller包路径（你的包名）
                .packagesToScan("com.hotel.system.controller")
                .build();
    }
}