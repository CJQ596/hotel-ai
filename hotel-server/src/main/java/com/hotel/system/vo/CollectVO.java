package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "收藏展示VO")
public class CollectVO {

    @Schema(description = "收藏ID")
    private Long id;

    @Schema(description = "房型ID")
    private Long roomTypeId;

    @Schema(description = "房型名称")
    private String roomTypeName;

    @Schema(description = "房型封面")
    private String coverImage;

    @Schema(description = "房型价格")
    private BigDecimal price;

    @Schema(description = "评分均值（1-5）")
    private BigDecimal avgScore;

    @Schema(description = "收藏标签")
    private String tag;

    @Schema(description = "收藏时间")
    private LocalDateTime createTime;
}
