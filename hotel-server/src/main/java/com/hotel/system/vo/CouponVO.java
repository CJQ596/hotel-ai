package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "优惠券")
public class CouponVO {

    private Long id;

    @Schema(description = "1代金券 2升房券")
    private Integer couponType;

    @Schema(description = "券类型描述")
    private String couponTypeDesc;

    private BigDecimal amount;

    @Schema(description = "1未使用 2已使用 3已过期")
    private Integer status;

    @Schema(description = "状态描述")
    private String statusDesc;

    private LocalDateTime expireTime;

    private LocalDateTime createTime;
}
