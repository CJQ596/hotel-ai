package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.dto.CommentPageQueryDTO;
import com.hotel.system.dto.ReplyCreateDTO;
import com.hotel.system.dto.ReportHandleDTO;
import com.hotel.system.service.CommentService;
import com.hotel.system.vo.CommentReportVO;
import com.hotel.system.vo.CommentVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/comment")
@Tag(name = "管理端-评论管理")
public class AdminCommentController {

    @Autowired
    private CommentService commentService;

    @RequiresPerm("comment:manage")
    @Operation(summary = "评论列表（支持筛选）")
    @GetMapping("/page")
    public R<Page<CommentVO>> page(CommentPageQueryDTO dto) {
        Page<CommentVO> page = commentService.adminPageComments(dto);
        return R.success(page);
    }

    @RequiresPerm("comment:manage")
    @Operation(summary = "商家回复（掌柜回复）")
    @PostMapping("/reply")
    public R<String> reply(@Valid @RequestBody ReplyCreateDTO dto) {
        commentService.replyComment(dto, true);
        return R.success("回复成功");
    }

    @RequiresPerm("comment:manage")
    @Operation(summary = "删除评论（逻辑删）")
    @DeleteMapping("/{commentId}")
    public R<String> delete(@PathVariable Long commentId) {
        commentService.adminDeleteComment(commentId);
        return R.success("评论已删除");
    }

    @RequiresPerm("comment:manage")
    @Operation(summary = "置顶/取消置顶")
    @PutMapping("/top/{commentId}")
    public R<String> toggleTop(@PathVariable Long commentId) {
        commentService.toggleTop(commentId);
        return R.success("操作成功");
    }

    @RequiresPerm("comment:manage")
    @Operation(summary = "举报列表")
    @GetMapping("/reports")
    public R<Page<CommentReportVO>> reports(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        Page<CommentReportVO> page = commentService.pageReports(pageNum, pageSize);
        return R.success(page);
    }

    @RequiresPerm("comment:manage")
    @Operation(summary = "处理举报")
    @PostMapping("/report/handle/{reportId}")
    public R<String> handleReport(@PathVariable Long reportId,
                                  @Valid @RequestBody ReportHandleDTO dto) {
        commentService.handleReport(reportId, dto);
        return R.success("处理完成");
    }
}
