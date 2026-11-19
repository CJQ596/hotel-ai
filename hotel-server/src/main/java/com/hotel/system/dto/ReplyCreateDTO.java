package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "回复评论请求")
public class ReplyCreateDTO {

    @NotNull(message = "评论ID不能为空")
    @Schema(description = "评论ID", example = "1")
    private Long commentId;

    @NotBlank(message = "回复内容不能为空")
    @Schema(description = "回复内容", example = "感谢您的评价，期待再次光临")
    private String content;
}
