package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "点餐订单商品项")
public class FoodOrderItemDTO {

    @NotNull(message = "商品ID不能为空")
    @Schema(description = "商品ID", example = "1")
    private Long productId;

    @NotNull
    @jakarta.validation.constraints.Max(99)
    @Min(value = 1, message = "数量至少为1")
    @Schema(description = "购买数量", example = "2", defaultValue = "1")
    private Integer count = 1;
}
