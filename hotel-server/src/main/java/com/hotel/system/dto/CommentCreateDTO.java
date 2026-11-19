package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "发表评论请求")
public class CommentCreateDTO {

    @NotBlank(message = "订单号不能为空")
    @Schema(description = "关联房间订单号", example = "ORD20260509000001")
    private String orderNo;

    @NotNull(message = "房型ID不能为空")
    @Schema(description = "房型ID", example = "1")
    private Long roomTypeId;

    @NotBlank(message = "评论内容不能为空")
    @Schema(description = "评论内容", example = "房间很舒适，服务态度好")
    private String content;

    @NotNull(message = "评分不能为空")
    @Min(value = 1, message = "评分最低1分")
    @Max(value = 5, message = "评分最高5分")
    @Schema(description = "评分 1-5", example = "5")
    private Integer score;

    @Schema(description = "图片URL列表（OSS上传后返回的URL）")
    private List<String> images;
}
