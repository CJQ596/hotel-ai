package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "积分兑换请求")
public class PointsExchangeDTO {

    @NotNull(message = "兑换积分不能为空")
    @Min(value = 100, message = "至少需要100积分")
    @Schema(description = "兑换积分数", example = "1000")
    private Integer points;

    @NotNull(message = "券类型不能为空")
    @Schema(description = "1代金券 2升房券", example = "1")
    private Integer couponType;
}
