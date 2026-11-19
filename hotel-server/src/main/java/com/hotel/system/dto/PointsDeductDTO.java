package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
@Schema(description = "积分抵扣请求")
public class PointsDeductDTO {

    @Min(value = 0, message = "积分不能为负")
    @Schema(description = "使用积分数（0=不使用）", example = "500")
    private Integer usePoints;
}
