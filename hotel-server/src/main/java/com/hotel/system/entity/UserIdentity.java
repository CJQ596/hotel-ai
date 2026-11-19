package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_identity")
public class UserIdentity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String realName;

    private String idCardType;

    private String idCardNo;

    private Integer verifyStatus;

    private LocalDateTime verifyTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
