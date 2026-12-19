package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hotel_customer")
public class HotelCustomer {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long roomId;
    private String roomNum;

    private String customerName;

    private String customerPhone;

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    @lombok.ToString.Exclude
    private String customerIdCard;

    private LocalDateTime checkInTime;

    private LocalDateTime checkOutTime;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
