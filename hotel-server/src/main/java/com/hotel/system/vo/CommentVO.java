package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "评论展示VO")
public class CommentVO {

    @Schema(description = "评论ID")
    private Long id;

    @Schema(description = "关联订单号")
    private String orderNo;

    @Schema(description = "评论用户ID")
    private Long userId;

    @Schema(description = "评论用户名")
    private String username;

    @Schema(description = "评论用户头像")
    private String avatar;

    @Schema(description = "房型ID")
    private Long roomTypeId;

    @Schema(description = "评论内容")
    private String content;

    @Schema(description = "评分 1-5")
    private Integer score;

    @Schema(description = "图片URL列表")
    private List<String> images;

    @Schema(description = "状态 1正常 0删除")
    private Integer status;

    @Schema(description = "是否置顶 0否 1是")
    private Integer isTop;

    @Schema(description = "点赞数")
    private Long likeCount;

    @Schema(description = "当前用户是否已点赞")
    private Boolean isLiked;

    @Schema(description = "回复列表")
    private List<ReplyVO> replies;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
