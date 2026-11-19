package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("comment_report")
public class CommentReport {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long commentId;

    private Long reporterId;

    private String reason;

    private Integer status;

    private Long handlerId;

    private String handleRemark;

    private LocalDateTime handleTime;

    private LocalDateTime createTime;
}
