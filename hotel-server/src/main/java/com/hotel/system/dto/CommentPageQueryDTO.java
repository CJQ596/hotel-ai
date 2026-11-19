package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "管理端评论分页查询")
public class CommentPageQueryDTO {

    @Schema(description = "房型ID（可选筛选）")
    private Long roomTypeId;

    @Schema(description = "评论状态 1正常 0删除")
    private Integer status;

    @Schema(description = "关键词搜索（匹配内容）")
    private String keyword;

    @Schema(description = "排序方式 time=时间 likes=点赞数")
    private String orderBy;

    @Schema(description = "页码", example = "1")
    private Integer pageNum = 1;

    @Schema(description = "每页条数", example = "20")
    private Integer pageSize = 20;
}
