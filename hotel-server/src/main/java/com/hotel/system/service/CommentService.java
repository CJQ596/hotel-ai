package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.dto.CommentCreateDTO;
import com.hotel.system.dto.CommentPageQueryDTO;
import com.hotel.system.dto.ReplyCreateDTO;
import com.hotel.system.dto.ReportCreateDTO;
import com.hotel.system.dto.ReportHandleDTO;
import com.hotel.system.entity.Comment;
import com.hotel.system.entity.CommentReport;
import com.hotel.system.vo.CommentReportVO;
import com.hotel.system.vo.CommentVO;

import java.util.List;

public interface CommentService extends IService<Comment> {

    /** 发表评论 */
    void publishComment(CommentCreateDTO dto);

    /** 评论分页列表（按房型） */
    Page<CommentVO> pageComments(Long roomTypeId, int pageNum, int pageSize, String orderBy);

    /** 商家/用户回复 */
    void replyComment(ReplyCreateDTO dto, boolean isAdmin);

    /** 点赞/取消点赞（toggle） */
    boolean toggleLike(Long commentId);

    /** 举报评论 */
    void reportComment(ReportCreateDTO dto);

    /** 用户删除自己的评论（逻辑删） */
    void deleteMyComment(Long commentId);

    // --- 管理端 ---

    /** 管理端评论分页（支持筛选） */
    Page<CommentVO> adminPageComments(CommentPageQueryDTO dto);

    /** 管理端删除评论（逻辑删） */
    void adminDeleteComment(Long commentId);

    /** 置顶/取消置顶 */
    void toggleTop(Long commentId);

    /** 举报列表 */
    Page<CommentReportVO> pageReports(int pageNum, int pageSize);

    /** 处理举报 */
    void handleReport(Long reportId, ReportHandleDTO dto);

    /** 同步Redis点赞数据到DB */
    int syncLikesFromRedis();
}
