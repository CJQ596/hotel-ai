package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "创建点餐订单请求参数")
public class FoodOrderCreateDTO {

    @NotNull(message = "请选择在住订单")
    private Long roomOrderId;

    @NotEmpty(message = "点餐商品不能为空")
    @Schema(description = "点餐商品列表")
    @Size(max = 50)
    private List<@NotNull @Valid FoodOrderItemDTO> items;
}
