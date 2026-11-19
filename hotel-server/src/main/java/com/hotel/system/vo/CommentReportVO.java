package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "举报记录VO")
public class CommentReportVO {

    @Schema(description = "举报ID")
    private Long id;

    @Schema(description = "被举报评论ID")
    private Long commentId;

    @Schema(description = "评论内容（截断）")
    private String commentContent;

    @Schema(description = "评论状态")
    private Integer commentStatus;

    @Schema(description = "举报人ID")
    private Long reporterId;

    @Schema(description = "举报原因")
    private String reason;

    @Schema(description = "处理状态 1待处理 2已处理-隐藏 3已忽略")
    private Integer status;

    @Schema(description = "处理状态描述")
    private String statusDesc;

    @Schema(description = "处理人ID")
    private Long handlerId;

    @Schema(description = "处理备注")
    private String handleRemark;

    @Schema(description = "处理时间")
    private LocalDateTime handleTime;

    @Schema(description = "举报时间")
    private LocalDateTime createTime;
}
