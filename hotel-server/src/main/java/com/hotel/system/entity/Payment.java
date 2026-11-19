package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("payment")
public class Payment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long userId;

    private BigDecimal orderAmount;

    private BigDecimal payAmount;

    private Integer pointsUsed;

    private String payType;

    private String transactionId;

    private Integer status;

    private LocalDateTime payTime;

    private LocalDateTime refundTime;

    private LocalDateTime createTime;
}
