package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "回复展示VO")
public class ReplyVO {

    @Schema(description = "回复ID")
    private Long id;

    @Schema(description = "关联评论ID")
    private Long commentId;

    @Schema(description = "回复类型 1酒店回复 2用户追评")
    private Integer replyType;

    @Schema(description = "回复类型描述")
    private String replyTypeDesc;

    @Schema(description = "回复人ID")
    private Long replyUserId;

    @Schema(description = "回复人用户名")
    private String replyUsername;

    @Schema(description = "回复人头像")
    private String replyAvatar;

    @Schema(description = "回复内容")
    private String content;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
