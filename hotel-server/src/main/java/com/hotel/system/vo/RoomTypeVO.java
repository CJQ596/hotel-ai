package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "用户端房型列表VO")
public class RoomTypeVO {

    @Schema(description = "房型ID")
    private Long id;

    @Schema(description = "酒店ID")
    private Long hotelId;

    @Schema(description = "酒店名称")
    private String hotelName;

    @Schema(description = "房型名称")
    private String typeName;

    @Schema(description = "价格")
    private BigDecimal price;

    @Schema(description = "面积(m2)")
    private Integer area;

    @Schema(description = "床数")
    private Integer bedNum;

    @Schema(description = "出租类型")
    private String rentType;

    @Schema(description = "封面图")
    private String coverImage;

    @Schema(description = "介绍")
    private String intro;

    @Schema(description = "可订房间数")
    private Integer availableCount;
}
