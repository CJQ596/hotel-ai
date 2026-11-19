package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "收藏标签VO")
public class CollectTagVO {

    @Schema(description = "标签名")
    private String tagName;

    @Schema(description = "该标签下的收藏数量")
    private Integer count;
}
