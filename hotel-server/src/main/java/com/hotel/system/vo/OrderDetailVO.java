package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "订单详情VO")
public class OrderDetailVO extends OrderVO {

    @Schema(description = "酒店名称")
    private String hotelName;

    @Schema(description = "顾客姓名")
    private String customerName;

    @Schema(description = "顾客手机号")
    private String customerPhone;

    @Schema(description = "入住时间")
    private LocalDateTime checkInTime;

    @Schema(description = "支付类型")
    private String payType;

    @Schema(description = "支付流水号")
    private String transactionId;

    @Schema(description = "积分抵扣金额")
    private BigDecimal pointsDeduct;
}
