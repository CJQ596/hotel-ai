package com.hotel.system.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "分页查询参数")
public class PageQuery {

    @Schema(description = "页码",defaultValue = "1")
    private Long pageNum = 1L;

    @Schema(description = "每页数量",defaultValue = "10")
    private Long pageSize = 10L;
}
