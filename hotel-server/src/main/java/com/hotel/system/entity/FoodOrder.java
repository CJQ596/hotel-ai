package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("food_order")
public class FoodOrder {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long userId;

    private Long roomOrderId;

    private String roomNum;

    private BigDecimal totalPrice;

    private BigDecimal payPrice;

    private Integer payStatus;

    private Integer orderStatus;

    private LocalDateTime payTime;

    /**
     * 预计送达分钟数，对应列 estimate_minutes。
     * 注意：对外 VO 仍叫 deliveryTime，避免改动前端契约。
     */
    private Integer estimateMinutes;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /**
     * 顾客姓名
     */
    private String customerName;

    /**
     * 顾客手机号
     */
    private String customerPhone;
}
