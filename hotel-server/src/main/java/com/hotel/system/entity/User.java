package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户实体类
 * <p>对应数据库表：user</p>
 */
@Data
@TableName("user")
public class User {

    /**
     * 用户ID，主键自增
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 手机号，登录账号
     */
    private String phone;

    /**
     * 登录密码（加密存储），序列化时忽略，避免泄露
     */
    @JsonIgnore
    private String password;

    /**
     * 是否已设置密码：0-否，1-是
     */
    private Integer passwordSet;

    /**
     * 用户昵称
     */
    private String username;

    /**
     * 用户头像地址
     */
    private String avatar;

    /**
     * 账号状态：0-禁用，1-正常
     */
    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;

    /**
     * 逻辑删除标记：0-未删除，1-已删除
     */
    private Integer isDeleted;
}
