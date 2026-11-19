package com.hotel.system.vo;

import com.hotel.system.entity.FoodOrderItem;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "点餐订单列表VO")
public class FoodOrderVO {

    @Schema(description = "订单ID")
    private Long id;

    @Schema(description = "订单编号")
    private String orderNo;

    @Schema(description = "房间号")
    private String roomNum;

    @Schema(description = "顾客姓名")
    private String customerName;

    @Schema(description = "顾客手机号")
    private String customerPhone;

    @Schema(description = "原价")
    private BigDecimal totalPrice;

    @Schema(description = "实付金额")
    private BigDecimal payPrice;

    @Schema(description = "支付状态")
    private Integer payStatus;

    @Schema(description = "支付状态描述")
    private String payStatusDesc;

    @Schema(description = "订单状态")
    private Integer orderStatus;

    @Schema(description = "订单状态描述")
    private String orderStatusDesc;

    @Schema(description = "预计送达(分钟)")
    private Integer deliveryTime;

    @Schema(description = "商品明细")
    private List<FoodOrderItem> items;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
