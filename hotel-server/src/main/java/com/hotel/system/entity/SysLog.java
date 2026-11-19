package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_log")
public class SysLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;       // 用户ID
    private String username;   // 用户名
    private String operation;  // 操作描述
    private String method;     // 方法
    private String params;     // 参数
    private Long executionTime; // 执行耗时(ms)
    private String ip;         // IP
    private LocalDateTime createTime; // 创建时间
}
