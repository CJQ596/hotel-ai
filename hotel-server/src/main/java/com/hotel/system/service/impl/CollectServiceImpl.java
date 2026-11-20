package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.Collect;
import com.hotel.system.entity.CollectTag;
import com.hotel.system.entity.Comment;
import com.hotel.system.entity.RoomType;
import com.hotel.system.mapper.CollectMapper;
import com.hotel.system.service.CollectService;
import com.hotel.system.service.CollectTagService;
import com.hotel.system.service.CommentService;
import com.hotel.system.service.RoomTypeService;
import com.hotel.system.util.RedisUtil;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.CollectTagVO;
import com.hotel.system.vo.CollectVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CollectServiceImpl extends ServiceImpl<CollectMapper, Collect>
        implements CollectService {

    private static final String COLLECT_SET_PREFIX = "collect:set:";
    private static final String DEFAULT_TAG = "默认";

    @Autowired
    private CollectTagService collectTagService;
    @Autowired
    private RoomTypeService roomTypeService;
    @Autowired
    private CommentService commentService;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private RedisUtil redisUtil;

    // ==================== 收藏/取消收藏 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleCollect(Long roomTypeId) {
        Long userId = UserContext.getUserId();
        String key = COLLECT_SET_PREFIX + userId;

        Collect existing = getOne(new LambdaQueryWrapper<Collect>()
                .eq(Collect::getUserId, userId)
                .eq(Collect::getRoomTypeId, roomTypeId));

        if (existing != null) {
            removeById(existing.getId());
            stringRedisTemplate.opsForSet().remove(key, roomTypeId.toString());
            log.info("取消收藏: userId={}, roomTypeId={}", userId, roomTypeId);
            return false;
        }

        Collect collect = new Collect();
        collect.setUserId(userId);
        collect.setRoomTypeId(roomTypeId);
        collect.setTag(DEFAULT_TAG);
        collect.setCreateTime(LocalDateTime.now());
        save(collect);

        stringRedisTemplate.opsForSet().add(key, roomTypeId.toString());

        log.info("收藏成功: userId={}, roomTypeId={}", userId, roomTypeId);
        return true;
    }

    @Override
    public boolean isCollected(Long roomTypeId) {
        Long userId = UserContext.getUserId();
        String key = COLLECT_SET_PREFIX + userId;
        Boolean isMember = stringRedisTemplate.opsForSet().isMember(key, roomTypeId.toString());
        return Boolean.TRUE.equals(isMember);
    }

    // ==================== 收藏列表 ====================

    @Override
    public Page<CollectVO> pageMyCollects(int pageNum, int pageSize, String tag) {
        Long userId = UserContext.getUserId();

        LambdaQueryWrapper<Collect> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Collect::getUserId, userId);
        if (tag != null && !tag.isBlank()) {
            wrapper.eq(Collect::getTag, tag);
        }
        wrapper.orderByDesc(Collect::getCreateTime);

        Page<Collect> page = page(new Page<>(pageNum, pageSize), wrapper);
        List<CollectVO> voList = buildCollectVOList(page.getRecords());

        Page<CollectVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    // ==================== 标签管理 ====================

    @Override
    public void updateTag(Long collectId, String tagName) {
        Long userId = UserContext.getUserId();
        Collect collect = getById(collectId);
        if (collect == null) {
            throw new BusinessException("收藏记录不存在");
        }
        if (!collect.getUserId().equals(userId)) {
            throw new BusinessException("无权操作该收藏");
        }
        collect.setTag(tagName);
        updateById(collect);
        log.info("修改收藏标签: collectId={}, tag={}", collectId, tagName);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> ids) {
        Long userId = UserContext.getUserId();
        List<Collect> collects = listByIds(ids);
        if (collects.isEmpty()) return;

        for (Collect c : collects) {
            if (!c.getUserId().equals(userId)) {
                throw new BusinessException("无权操作他人收藏");
            }
        }

        removeByIds(ids);
        String key = COLLECT_SET_PREFIX + userId;
        for (Collect c : collects) {
            stringRedisTemplate.opsForSet().remove(key, c.getRoomTypeId().toString());
        }
        log.info("批量删除收藏: userId={}, count={}", userId, ids.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchUpdateTag(List<Long> ids, String tagName) {
        Long userId = UserContext.getUserId();
        List<Collect> collects = listByIds(ids);
        if (collects.isEmpty()) return;

        for (Collect c : collects) {
            if (!c.getUserId().equals(userId)) {
                throw new BusinessException("无权操作他人收藏");
            }
            c.setTag(tagName);
        }
        updateBatchById(collects);
        log.info("批量修改标签: userId={}, count={}, tag={}", userId, ids.size(), tagName);
    }

    @Override
    public void createTag(String tagName) {
        Long userId = UserContext.getUserId();
        CollectTag existing = collectTagService.getOne(
                new LambdaQueryWrapper<CollectTag>()
                        .eq(CollectTag::getUserId, userId)
                        .eq(CollectTag::getTagName, tagName));
        if (existing != null) {
            throw new BusinessException("标签已存在");
        }
        CollectTag tag = new CollectTag();
        tag.setUserId(userId);
        tag.setTagName(tagName);
        tag.setCreateTime(LocalDateTime.now());
        collectTagService.save(tag);
        log.info("创建标签: userId={}, tagName={}", userId, tagName);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTag(String tagName) {
        Long userId = UserContext.getUserId();

        collectTagService.remove(new LambdaQueryWrapper<CollectTag>()
                .eq(CollectTag::getUserId, userId)
                .eq(CollectTag::getTagName, tagName));

        List<Collect> collects = list(new LambdaQueryWrapper<Collect>()
                .eq(Collect::getUserId, userId)
                .eq(Collect::getTag, tagName));
        for (Collect c : collects) {
            c.setTag(DEFAULT_TAG);
        }
        if (!collects.isEmpty()) {
            updateBatchById(collects);
        }
        log.info("删除标签: userId={}, tagName={}, affectedCollects={}", userId, tagName, collects.size());
    }

    @Override
    public List<CollectTagVO> myTags() {
        Long userId = UserContext.getUserId();

        List<Collect> allCollects = list(new LambdaQueryWrapper<Collect>()
                .eq(Collect::getUserId, userId));

        Map<String, Long> tagCountMap = allCollects.stream()
                .collect(Collectors.groupingBy(Collect::getTag, Collectors.counting()));

        List<CollectTag> customTags = collectTagService.list(
                new LambdaQueryWrapper<CollectTag>()
                        .eq(CollectTag::getUserId, userId));

        for (CollectTag ct : customTags) {
            tagCountMap.putIfAbsent(ct.getTagName(), 0L);
        }

        return tagCountMap.entrySet().stream()
                .map(e -> {
                    CollectTagVO vo = new CollectTagVO();
                    vo.setTagName(e.getKey());
                    vo.setCount(e.getValue().intValue());
                    return vo;
                })
                .collect(Collectors.toList());
    }

    // ==================== 私有方法 ====================

    private List<CollectVO> buildCollectVOList(List<Collect> collects) {
        if (collects.isEmpty()) return Collections.emptyList();

        Set<Long> roomTypeIds = collects.stream()
                .map(Collect::getRoomTypeId)
                .collect(Collectors.toSet());

        Map<Long, RoomType> roomTypeMap = roomTypeService.listByIds(roomTypeIds).stream()
                .collect(Collectors.toMap(RoomType::getId, rt -> rt));

        Map<Long, BigDecimal> avgScoreMap = buildAvgScoreMap(roomTypeIds);

        return collects.stream().map(c -> {
            CollectVO vo = new CollectVO();
            vo.setId(c.getId());
            vo.setRoomTypeId(c.getRoomTypeId());
            RoomType rt = roomTypeMap.get(c.getRoomTypeId());
            if (rt != null) {
                vo.setRoomTypeName(rt.getTypeName());
                vo.setCoverImage(rt.getCoverImage());
                vo.setPrice(rt.getPrice());
            }
            vo.setAvgScore(avgScoreMap.getOrDefault(c.getRoomTypeId(), BigDecimal.ZERO));
            vo.setTag(c.getTag());
            vo.setCreateTime(c.getCreateTime());
            return vo;
        }).collect(Collectors.toList());
    }

    private Map<Long, BigDecimal> buildAvgScoreMap(Set<Long> roomTypeIds) {
        if (roomTypeIds.isEmpty()) return Collections.emptyMap();

        List<Comment> comments = commentService.list(
                new LambdaQueryWrapper<Comment>()
                        .in(Comment::getRoomTypeId, roomTypeIds)
                        .eq(Comment::getStatus, 1));

        return comments.stream()
                .collect(Collectors.groupingBy(
                        Comment::getRoomTypeId,
                        Collectors.collectingAndThen(
                                Collectors.averagingInt(Comment::getScore),
                                avg -> BigDecimal.valueOf(avg).setScale(1, RoundingMode.HALF_UP)
                        )
                ));
    }
}
