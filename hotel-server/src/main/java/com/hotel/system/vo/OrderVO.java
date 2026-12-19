package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Schema(description = "订单列表VO")
public class OrderVO {

    private Long id;
    private String orderNo;
    private Long userId;
    private String phone;
    private Long roomTypeId;
    private String typeName;
    private String hotelName;
    private LocalDateTime updateTime;
    private Long roomId;
    private String roomNum;
    private String rentType;
    private LocalDate checkIn;
    private LocalDate checkOut;
    private Integer days;
    private BigDecimal totalPrice;
    private BigDecimal payPrice;
    private Integer orderStatus;
    private String orderStatusDesc;
    private Integer payStatus;
    private String payStatusDesc;
    private LocalDateTime payTime;
    private LocalDateTime cancelTime;
    private LocalDateTime createTime;
}
