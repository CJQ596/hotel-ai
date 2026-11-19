package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.common.R;
import com.hotel.system.dto.CommentCreateDTO;
import com.hotel.system.dto.ReplyCreateDTO;
import com.hotel.system.dto.ReportCreateDTO;
import com.hotel.system.service.CommentService;
import com.hotel.system.vo.CommentVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/user/comment")
@Tag(name = "用户-评论")
public class UserCommentController {

    @Autowired
    private CommentService commentService;

    @Operation(summary = "发表评论")
    @PostMapping("/publish")
    public R<String> publish(@Valid @RequestBody CommentCreateDTO dto) {
        commentService.publishComment(dto);
        return R.success("评论发表成功");
    }

    @Operation(summary = "评论分页列表（按房型）")
    @GetMapping("/page/{roomTypeId}")
    public R<Page<CommentVO>> page(
            @PathVariable Long roomTypeId,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(defaultValue = "time") String orderBy) {
        Page<CommentVO> page = commentService.pageComments(roomTypeId, pageNum, pageSize, orderBy);
        return R.success(page);
    }

    @Operation(summary = "回复评论（用户追评）")
    @PostMapping("/reply")
    public R<String> reply(@Valid @RequestBody ReplyCreateDTO dto) {
        commentService.replyComment(dto, false);
        return R.success("回复成功");
    }

    @Operation(summary = "点赞/取消点赞")
    @PostMapping("/like/{commentId}")
    public R<Boolean> like(@PathVariable Long commentId) {
        boolean liked = commentService.toggleLike(commentId);
        return R.success(liked);
    }

    @Operation(summary = "举报评论")
    @PostMapping("/report")
    public R<String> report(@Valid @RequestBody ReportCreateDTO dto) {
        commentService.reportComment(dto);
        return R.success("举报已提交");
    }

    @Operation(summary = "删除自己的评论")
    @DeleteMapping("/{commentId}")
    public R<String> deleteMy(@PathVariable Long commentId) {
        commentService.deleteMyComment(commentId);
        return R.success("评论已删除");
    }
}
