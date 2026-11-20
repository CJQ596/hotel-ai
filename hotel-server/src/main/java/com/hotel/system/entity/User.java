package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户实体类
 * 对应的数据库表为：user
 */
@Data
@TableName("user") //Mybatis-Plus绑定对应的数据库表名
public class User {

    @TableId(type = IdType.AUTO) // 设置主键类型为自增
    private Long id;

    private String phone;

    @JsonIgnore
    private String password;

    private Integer passwordSet;

    private String username;

    private String avatar;

    private Integer status;

    private LocalDateTime createTime; // 创建时间

    private LocalDateTime updateTime; // 更新时间

    private Integer isDeleted; //逻辑删除 0否 1是
}
