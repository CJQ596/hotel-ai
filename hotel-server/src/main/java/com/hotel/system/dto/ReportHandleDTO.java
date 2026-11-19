package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "处理举报请求")
public class ReportHandleDTO {

    @NotNull(message = "处理动作不能为空")
    @Schema(description = "处理动作: 2=隐藏评论 3=忽略举报", example = "2")
    private Integer action;

    @Schema(description = "处理备注", example = "经核实存在违规内容，已隐藏")
    private String handleRemark;
}
