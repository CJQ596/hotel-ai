package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "创建点餐订单请求参数")
public class FoodOrderCreateDTO {

    @NotBlank(message = "房间号不能为空")
    @Schema(description = "房间号")
    private String roomNum;

    @Schema(description = "订单备注")
    private String remark;

    @NotEmpty(message = "点餐商品不能为空")
    @Schema(description = "点餐商品列表")
    private List<FoodOrderItemDTO> items;
}
