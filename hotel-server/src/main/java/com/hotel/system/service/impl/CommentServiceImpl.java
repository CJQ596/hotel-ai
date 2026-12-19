package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotel.system.dto.CommentCreateDTO;
import com.hotel.system.dto.CommentPageQueryDTO;
import com.hotel.system.dto.ReplyCreateDTO;
import com.hotel.system.dto.ReportCreateDTO;
import com.hotel.system.dto.ReportHandleDTO;
import com.hotel.system.entity.Comment;
import com.hotel.system.entity.CommentLike;
import com.hotel.system.entity.CommentReply;
import com.hotel.system.entity.CommentReport;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.entity.User;
import com.hotel.system.enums.OrderStatusEnum;
import com.hotel.system.mapper.CommentMapper;
import com.hotel.system.service.CommentLikeService;
import com.hotel.system.service.CommentReplyService;
import com.hotel.system.service.CommentReportService;
import com.hotel.system.service.CommentService;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.service.UserService;
import com.hotel.system.util.RedisUtil;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.CommentReportVO;
import com.hotel.system.vo.CommentVO;
import com.hotel.system.vo.ReplyVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CommentServiceImpl extends ServiceImpl<CommentMapper, Comment>
        implements CommentService {

    private static final String LIKES_KEY_PREFIX = "comment:likes:";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private CommentReplyService commentReplyService;
    @Autowired
    private CommentLikeService commentLikeService;
    @Autowired
    private CommentReportService commentReportService;
    @Autowired
    private RoomOrderService roomOrderService;
    @Autowired
    private UserService userService;
    @Autowired
    private RedisUtil redisUtil;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    // ==================== 用户端 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishComment(CommentCreateDTO dto) {
        Long userId = UserContext.getUserId();

        RoomOrder order = roomOrderService.getOne(
                new LambdaQueryWrapper<RoomOrder>()
                        .eq(RoomOrder::getOrderNo, dto.getOrderNo())
        );
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (!order.getUserId().equals(userId)) {
            throw new BusinessException("该订单不属于当前用户");
        }
        if (!order.getOrderStatus().equals(OrderStatusEnum.FINISH.getCode())) {
            throw new BusinessException("订单未完成，暂不可评价");
        }

        Comment existing = getOne(new LambdaQueryWrapper<Comment>()
                .eq(Comment::getOrderNo, dto.getOrderNo()));
        if (existing != null) {
            throw new BusinessException("该订单已评价，请勿重复评价");
        }

        Comment comment = new Comment();
        comment.setOrderNo(dto.getOrderNo());
        comment.setUserId(userId);
        comment.setRoomTypeId(order.getRoomTypeId());
        comment.setContent(dto.getContent());
        comment.setScore(dto.getScore());
        comment.setImages(toJson(dto.getImages()));
        comment.setStatus(1);
        comment.setIsTop(0);
        comment.setCreateTime(LocalDateTime.now());
        save(comment);

        log.info("发表评论: userId={}, orderNo={}, score={}", userId, dto.getOrderNo(), dto.getScore());
    }

    @Override
    public Page<CommentVO> pageComments(Long roomTypeId, int pageNum, int pageSize, String orderBy) {
        Long currentUserId = UserContext.getUserId();

        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Comment::getRoomTypeId, roomTypeId)
                .eq(Comment::getStatus, 1);
        if ("score".equals(orderBy)) {
            wrapper.orderByDesc(Comment::getScore);
        } else {
            wrapper.orderByDesc(Comment::getIsTop)
                    .orderByDesc(Comment::getCreateTime);
        }

        Page<Comment> page = page(new Page<>(pageNum, pageSize), wrapper);
        List<CommentVO> voList = buildCommentVOList(page.getRecords(), currentUserId);
        voList.forEach(review -> review.setOrderNo(null));

        Page<CommentVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replyComment(ReplyCreateDTO dto, boolean isAdmin) {
        Long userId = UserContext.getUserId();

        Comment comment = getById(dto.getCommentId());
        if (comment == null || comment.getStatus() == 0) {
            throw new BusinessException("评论不存在或已删除");
        }

        CommentReply reply = new CommentReply();
        reply.setCommentId(dto.getCommentId());
        reply.setReplyType(isAdmin ? 1 : 2);
        reply.setReplyUserId(userId);
        reply.setContent(dto.getContent());
        reply.setStatus(1);
        reply.setCreateTime(LocalDateTime.now());
        commentReplyService.save(reply);

        log.info("回复评论: commentId={}, userId={}, isAdmin={}", dto.getCommentId(), userId, isAdmin);
    }

    @Override
    public boolean toggleLike(Long commentId) {
        Long userId = UserContext.getUserId();
        String key = LIKES_KEY_PREFIX + commentId;

        Boolean isMember = stringRedisTemplate.opsForSet().isMember(key, userId.toString());
        if (Boolean.TRUE.equals(isMember)) {
            stringRedisTemplate.opsForSet().remove(key, userId.toString());
            return false;
        } else {
            stringRedisTemplate.opsForSet().add(key, userId.toString());
            return true;
        }
    }

    @Override
    public void reportComment(ReportCreateDTO dto) {
        Long userId = UserContext.getUserId();

        Comment comment = getById(dto.getCommentId());
        if (comment == null || comment.getStatus() == 0) {
            throw new BusinessException("评论不存在或已删除");
        }

        CommentReport existing = commentReportService.getOne(
                new LambdaQueryWrapper<CommentReport>()
                        .eq(CommentReport::getCommentId, dto.getCommentId())
                        .eq(CommentReport::getReporterId, userId)
        );
        if (existing != null) {
            throw new BusinessException("您已举报过该评论，请等待处理");
        }

        CommentReport report = new CommentReport();
        report.setCommentId(dto.getCommentId());
        report.setReporterId(userId);
        report.setReason(dto.getReason());
        report.setStatus(1);
        report.setCreateTime(LocalDateTime.now());
        commentReportService.save(report);

        log.info("举报评论: commentId={}, reporterId={}", dto.getCommentId(), userId);
    }

    @Override
    public void deleteMyComment(Long commentId) {
        Long userId = UserContext.getUserId();
        Comment comment = getById(commentId);
        if (comment == null) {
            throw new BusinessException("评论不存在");
        }
        if (!comment.getUserId().equals(userId)) {
            throw new BusinessException("只能删除自己的评论");
        }
        comment.setStatus(0);
        updateById(comment);

        redisUtil.delete(LIKES_KEY_PREFIX + commentId);
    }

    // ==================== 管理端 ====================

    @Override
    public Page<CommentVO> adminPageComments(CommentPageQueryDTO dto) {
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<>();

        if (dto.getRoomTypeId() != null) {
            wrapper.eq(Comment::getRoomTypeId, dto.getRoomTypeId());
        }
        if (dto.getStatus() != null) {
            wrapper.eq(Comment::getStatus, dto.getStatus());
        }
        if (dto.getKeyword() != null && !dto.getKeyword().isBlank()) {
            wrapper.like(Comment::getContent, dto.getKeyword());
        }

        if ("likes".equals(dto.getOrderBy())) {
            wrapper.orderByDesc(Comment::getIsTop)
                    .orderByDesc(Comment::getCreateTime);
        } else {
            wrapper.orderByDesc(Comment::getIsTop)
                    .orderByDesc(Comment::getCreateTime);
        }

        Page<Comment> page = page(new Page<>(dto.getPageNum(), dto.getPageSize()), wrapper);

        Long currentUserId = UserContext.getUserId();
        List<CommentVO> voList = buildCommentVOList(page.getRecords(), currentUserId);

        Page<CommentVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public void adminDeleteComment(Long commentId) {
        Comment comment = getById(commentId);
        if (comment == null) {
            throw new BusinessException("评论不存在");
        }
        comment.setStatus(0);
        updateById(comment);

        redisUtil.delete(LIKES_KEY_PREFIX + commentId);
        log.info("管理端删除评论: commentId={}", commentId);
    }

    @Override
    public void toggleTop(Long commentId) {
        Comment comment = getById(commentId);
        if (comment == null) {
            throw new BusinessException("评论不存在");
        }
        comment.setIsTop(comment.getIsTop() == 1 ? 0 : 1);
        updateById(comment);
        log.info("置顶切换: commentId={}, isTop={}", commentId, comment.getIsTop());
    }

    @Override
    public Page<CommentReportVO> pageReports(int pageNum, int pageSize) {
        Page<CommentReport> page = commentReportService.page(
                new Page<>(pageNum, pageSize),
                new LambdaQueryWrapper<CommentReport>()
                        .orderByAsc(CommentReport::getStatus)
                        .orderByDesc(CommentReport::getCreateTime)
        );

        Set<Long> commentIds = page.getRecords().stream()
                .map(CommentReport::getCommentId)
                .collect(Collectors.toSet());

        final Map<Long, Comment> commentMap = commentIds.isEmpty()
                ? Collections.emptyMap()
                : listByIds(commentIds).stream()
                    .collect(Collectors.toMap(Comment::getId, c -> c));

        List<CommentReportVO> voList = page.getRecords().stream().map(r -> {
            CommentReportVO vo = new CommentReportVO();
            vo.setId(r.getId());
            vo.setCommentId(r.getCommentId());
            Comment c = commentMap.get(r.getCommentId());
            if (c != null) {
                vo.setCommentContent(c.getContent().length() > 100
                        ? c.getContent().substring(0, 100) + "..." : c.getContent());
                vo.setCommentStatus(c.getStatus());
            }
            vo.setReporterId(r.getReporterId());
            vo.setReason(r.getReason());
            vo.setStatus(r.getStatus());
            vo.setStatusDesc(getReportStatusDesc(r.getStatus()));
            vo.setHandlerId(r.getHandlerId());
            vo.setHandleRemark(r.getHandleRemark());
            vo.setHandleTime(r.getHandleTime());
            vo.setCreateTime(r.getCreateTime());
            return vo;
        }).collect(Collectors.toList());

        Page<CommentReportVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleReport(Long reportId, ReportHandleDTO dto) {
        Long handlerId = UserContext.getUserId();
        CommentReport report = commentReportService.getById(reportId);
        if (report == null) {
            throw new BusinessException("举报记录不存在");
        }
        if (report.getStatus() != 1) {
            throw new BusinessException("该举报已处理过");
        }

        report.setStatus(dto.getAction());
        report.setHandlerId(handlerId);
        report.setHandleRemark(dto.getHandleRemark());
        report.setHandleTime(LocalDateTime.now());
        commentReportService.updateById(report);

        if (dto.getAction() == 2) {
            Comment comment = getById(report.getCommentId());
            if (comment != null) {
                comment.setStatus(0);
                updateById(comment);
                redisUtil.delete(LIKES_KEY_PREFIX + comment.getId());
            }
        }

        log.info("处理举报: reportId={}, action={}, handlerId={}", reportId, dto.getAction(), handlerId);
    }

    @Override
    public int syncLikesFromRedis() {
        int totalSynced = 0;
        Set<String> keys = redisTemplate.keys(LIKES_KEY_PREFIX + "*");
        if (keys == null || keys.isEmpty()) return 0;

        for (String key : keys) {
            try {
                Long commentId = Long.parseLong(key.substring(LIKES_KEY_PREFIX.length()));
                Set<String> userIds = stringRedisTemplate.opsForSet().members(key);
                if (userIds == null || userIds.isEmpty()) continue;

                for (String uid : userIds) {
                    Long userId = Long.parseLong(uid);
                    CommentLike existing = commentLikeService.getOne(
                            new LambdaQueryWrapper<CommentLike>()
                                    .eq(CommentLike::getCommentId, commentId)
                                    .eq(CommentLike::getUserId, userId)
                    );
                    if (existing == null) {
                        CommentLike like = new CommentLike();
                        like.setCommentId(commentId);
                        like.setUserId(userId);
                        like.setCreateTime(LocalDateTime.now());
                        commentLikeService.save(like);
                        totalSynced++;
                    }
                }
            } catch (Exception e) {
                log.error("同步点赞数据失败: key={}", key, e);
            }
        }

        log.info("点赞数据同步完成: synced={}", totalSynced);
        return totalSynced;
    }

    // ==================== 私有方法 ====================

    private List<CommentVO> buildCommentVOList(List<Comment> comments, Long currentUserId) {
        if (comments.isEmpty()) return Collections.emptyList();

        Set<Long> userIds = comments.stream().map(Comment::getUserId).collect(Collectors.toSet());
        Set<Long> commentIds = comments.stream().map(Comment::getId).collect(Collectors.toSet());

        Map<Long, User> userMap = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        List<CommentReply> allReplies = commentReplyService.list(
                new LambdaQueryWrapper<CommentReply>()
                        .in(CommentReply::getCommentId, commentIds)
                        .eq(CommentReply::getStatus, 1)
                        .orderByAsc(CommentReply::getCreateTime)
        );

        Set<Long> replyUserIds = allReplies.stream()
                .map(CommentReply::getReplyUserId)
                .collect(Collectors.toSet());
        final Map<Long, User> replyUserMap = replyUserIds.isEmpty()
                ? new HashMap<>()
                : userService.listByIds(replyUserIds).stream()
                    .collect(Collectors.toMap(User::getId, u -> u));

        Map<Long, List<CommentReply>> replyMap = allReplies.stream()
                .collect(Collectors.groupingBy(CommentReply::getCommentId));

        List<String> likeKeys = commentIds.stream()
                .map(id -> LIKES_KEY_PREFIX + id)
                .collect(Collectors.toList());

        return comments.stream().map(c -> {
            CommentVO vo = new CommentVO();
            vo.setId(c.getId());
            vo.setOrderNo(c.getOrderNo());
            vo.setUserId(c.getUserId());
            User u = userMap.get(c.getUserId());
            vo.setUsername(u != null ? u.getUsername() : "匿名用户");
            vo.setAvatar(u != null ? u.getAvatar() : null);
            vo.setRoomTypeId(c.getRoomTypeId());
            vo.setContent(c.getContent());
            vo.setScore(c.getScore());
            vo.setImages(fromJson(c.getImages()));
            vo.setStatus(c.getStatus());
            vo.setIsTop(c.getIsTop());
            vo.setCreateTime(c.getCreateTime());

            String likeKey = LIKES_KEY_PREFIX + c.getId();
            Long likeCount = stringRedisTemplate.opsForSet().size(likeKey);
            vo.setLikeCount(likeCount != null ? likeCount : 0);

            Boolean isLiked = stringRedisTemplate.opsForSet().isMember(likeKey, currentUserId.toString());
            vo.setIsLiked(Boolean.TRUE.equals(isLiked));

            List<CommentReply> replies = replyMap.getOrDefault(c.getId(), Collections.emptyList());
            vo.setReplies(replies.stream().map(r -> {
                ReplyVO rv = new ReplyVO();
                rv.setId(r.getId());
                rv.setCommentId(r.getCommentId());
                rv.setReplyType(r.getReplyType());
                rv.setReplyTypeDesc(r.getReplyType() == 1 ? "酒店回复" : "用户追评");
                rv.setReplyUserId(r.getReplyUserId());
                User ru = replyUserMap.get(r.getReplyUserId());
                rv.setReplyUsername(ru != null ? ru.getUsername() : "匿名用户");
                rv.setReplyAvatar(ru != null ? ru.getAvatar() : null);
                rv.setContent(r.getContent());
                rv.setCreateTime(r.getCreateTime());
                return rv;
            }).collect(Collectors.toList()));

            return vo;
        }).collect(Collectors.toList());
    }

    private String toJson(List<String> list) {
        if (list == null || list.isEmpty()) return null;
        try {
            return OBJECT_MAPPER.writeValueAsString(list);
        } catch (JsonProcessingException e) {
            log.error("序列化图片列表失败", e);
            return null;
        }
    }

    private List<String> fromJson(String json) {
        if (json == null || json.isBlank()) return Collections.emptyList();
        try {
            return OBJECT_MAPPER.readValue(json, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            log.error("反序列化图片列表失败: {}", json, e);
            return Collections.emptyList();
        }
    }

    private String getReportStatusDesc(Integer status) {
        if (status == null) return "未知";
        switch (status) {
            case 1: return "待处理";
            case 2: return "已处理-隐藏";
            case 3: return "已忽略";
            default: return "未知";
        }
    }
}
