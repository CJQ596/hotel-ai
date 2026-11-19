package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "举报评论请求")
public class ReportCreateDTO {

    @NotNull(message = "评论ID不能为空")
    @Schema(description = "被举报的评论ID", example = "1")
    private Long commentId;

    @Schema(description = "举报原因", example = "含有广告信息")
    private String reason;
}
