package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "批量操作收藏请求")
public class BatchCollectDTO {

    @NotEmpty(message = "收藏ID列表不能为空")
    @Schema(description = "收藏ID列表")
    private List<Long> ids;

    @Schema(description = "目标标签名（批量改标签时使用）")
    private String tagName;
}
