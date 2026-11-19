package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "积分记录")
public class PointsRecordVO {

    private Long id;

    private Integer points;

    private Integer type;

    @Schema(description = "类型描述")
    private String typeDesc;

    private String remark;

    private LocalDateTime createTime;
}
