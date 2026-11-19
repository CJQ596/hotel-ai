package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("coupon")
public class Coupon {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 1代金券 2升房券 */
    private Integer couponType;

    private BigDecimal amount;

    /** 1未使用 2已使用 3已过期 */
    private Integer status;

    private LocalDateTime expireTime;

    private LocalDateTime useTime;

    private LocalDateTime createTime;
}
