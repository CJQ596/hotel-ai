package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("room_order")
public class RoomOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long userId;

    private Long roomTypeId;

    private Long roomId;

    private String rentType;

    private LocalDate checkIn;

    private LocalDate checkOut;

    private Integer days;

    private BigDecimal totalPrice;

    private BigDecimal payPrice;

    private Integer orderStatus;

    private Integer payStatus;

    private LocalDateTime payTime;

    private LocalDateTime cancelTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
