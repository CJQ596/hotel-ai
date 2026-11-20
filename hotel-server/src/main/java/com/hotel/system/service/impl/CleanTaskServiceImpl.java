package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.common.PageQuery;
import com.hotel.system.dto.AiCleanGenerateDTO;
import com.hotel.system.dto.CleanTaskAssignDTO;
import com.hotel.system.dto.CleanTaskCreateDTO;
import com.hotel.system.dto.CleanTaskErrorDTO;
import com.hotel.system.entity.CleanTask;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.User;
import com.hotel.system.enums.CleanStatusEnum;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.CleanTaskMapper;
import com.hotel.system.service.CleanTaskService;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.UserService;
import com.hotel.system.util.LockUtil;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.CleanTaskVO;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CleanTaskServiceImpl extends ServiceImpl<CleanTaskMapper, CleanTask> implements CleanTaskService {

    @Autowired
    private RoomService roomService;

    @Autowired
    private UserService userService;

    @Autowired
    private LockUtil lockUtil;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CleanTaskVO createTask(CleanTaskCreateDTO dto) {
        Room room = roomService.getById(dto.getRoomId());
        if (room == null) {
            throw new BusinessException("房间不存在");
        }
        if (RoomStatusEnum.OCCUPIED.getCode().equals(room.getStatus())) {
            throw new BusinessException("该房间正在入住中，无法创建清扫任务");
        }

        CleanTask task = new CleanTask();
        task.setRoomId(dto.getRoomId());
        task.setRoomNum(room.getRoomNum());
        task.setStatus(CleanStatusEnum.PENDING_ASSIGN.getCode());
        task.setCreateTime(LocalDateTime.now());
        save(task);

        return toVO(task);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignTask(CleanTaskAssignDTO dto) {
        CleanTask task = getById(dto.getTaskId());
        if (task == null) {
            throw new BusinessException("任务不存在");
        }

        CleanStatusEnum current = CleanStatusEnum.fromCode(task.getStatus());
        if (!current.canTransitTo(CleanStatusEnum.ASSIGNED.getCode())) {
            throw new BusinessException("当前状态[" + current.getDesc() + "]不允许分配");
        }

        User cleaner = userService.getById(dto.getCleanerId());
        if (cleaner == null) {
            throw new BusinessException("保洁员不存在");
        }

        UpdateWrapper<CleanTask> uw = new UpdateWrapper<>();
        uw.eq("id", dto.getTaskId());
        uw.eq("status", task.getStatus());
        uw.set("status", CleanStatusEnum.ASSIGNED.getCode());
        uw.set("cleaner_id", dto.getCleanerId());
        uw.set("assign_time", LocalDateTime.now());
        if (!update(uw)) {
            throw new BusinessException("任务状态已变更，请刷新后重试");
        }
    }

    @Override
    public Page<CleanTaskVO> page(PageQuery pageQuery, Integer status, Long cleanerId) {
        Page<CleanTask> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<CleanTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(status != null, CleanTask::getStatus, status);
        wrapper.eq(cleanerId != null, CleanTask::getCleanerId, cleanerId);
        wrapper.orderByDesc(CleanTask::getCreateTime);
        page(page, wrapper);

        return convertToVOPage(page);
    }

    @Override
    public Page<CleanTaskVO> myTasks(PageQuery pageQuery) {
        Long currentUserId = UserContext.getUserId();
        Page<CleanTask> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<CleanTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CleanTask::getCleanerId, currentUserId);
        wrapper.in(CleanTask::getStatus, List.of(
                CleanStatusEnum.ASSIGNED.getCode(),
                CleanStatusEnum.IN_PROGRESS.getCode(),
                CleanStatusEnum.ERROR.getCode()));
        wrapper.orderByDesc(CleanTask::getCreateTime);
        page(page, wrapper);

        return convertToVOPage(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptTask(Long taskId) {
        RLock lock = lockUtil.lock("clean:task:lock:" + taskId);
        try {
            CleanTask task = getById(taskId);
            if (task == null) {
                throw new BusinessException("任务不存在");
            }

            Long currentUserId = UserContext.getUserId();
            if (!currentUserId.equals(task.getCleanerId())) {
                throw new BusinessException("只能接单自己的任务");
            }

            CleanStatusEnum current = CleanStatusEnum.fromCode(task.getStatus());
            if (!current.canTransitTo(CleanStatusEnum.IN_PROGRESS.getCode())) {
                throw new BusinessException("当前状态[" + current.getDesc() + "]不允许接单");
            }

            UpdateWrapper<CleanTask> uw = new UpdateWrapper<>();
            uw.eq("id", taskId);
            uw.eq("status", task.getStatus());
            uw.set("status", CleanStatusEnum.IN_PROGRESS.getCode());
            uw.set("start_time", LocalDateTime.now());
            if (!update(uw)) {
                throw new BusinessException("任务状态已变更，请刷新后重试");
            }

            Room room = roomService.getById(task.getRoomId());
            if (room != null && !RoomStatusEnum.CLEANING.getCode().equals(room.getStatus())) {
                room.setStatus(RoomStatusEnum.CLEANING.getCode());
                roomService.updateById(room);
            }
        } finally {
            lockUtil.unlock(lock);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishTask(Long taskId) {
        RLock lock = lockUtil.lock("clean:task:lock:" + taskId);
        try {
            CleanTask task = getById(taskId);
            if (task == null) {
                throw new BusinessException("任务不存在");
            }

            Long currentUserId = UserContext.getUserId();
            if (!currentUserId.equals(task.getCleanerId())) {
                throw new BusinessException("只能完成自己的任务");
            }

            CleanStatusEnum current = CleanStatusEnum.fromCode(task.getStatus());
            if (!current.canTransitTo(CleanStatusEnum.FINISHED.getCode())) {
                throw new BusinessException("当前状态[" + current.getDesc() + "]不允许完成");
            }

            UpdateWrapper<CleanTask> uw = new UpdateWrapper<>();
            uw.eq("id", taskId);
            uw.eq("status", task.getStatus());
            uw.set("status", CleanStatusEnum.FINISHED.getCode());
            uw.set("finish_time", LocalDateTime.now());
            if (!update(uw)) {
                throw new BusinessException("任务状态已变更，请刷新后重试");
            }

            Room room = roomService.getById(task.getRoomId());
            if (room != null) {
                room.setStatus(RoomStatusEnum.FREE.getCode());
                roomService.updateById(room);
            }
        } finally {
            lockUtil.unlock(lock);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reportError(CleanTaskErrorDTO dto) {
        RLock lock = lockUtil.lock("clean:task:lock:" + dto.getTaskId());
        try {
            CleanTask task = getById(dto.getTaskId());
            if (task == null) {
                throw new BusinessException("任务不存在");
            }

            Long currentUserId = UserContext.getUserId();
            if (!currentUserId.equals(task.getCleanerId())) {
                throw new BusinessException("只能上报自己的任务异常");
            }

            CleanStatusEnum current = CleanStatusEnum.fromCode(task.getStatus());
            if (!current.canTransitTo(CleanStatusEnum.ERROR.getCode())) {
                throw new BusinessException("当前状态[" + current.getDesc() + "]不允许上报异常");
            }

            UpdateWrapper<CleanTask> uw = new UpdateWrapper<>();
            uw.eq("id", dto.getTaskId());
            uw.eq("status", task.getStatus());
            uw.set("status", CleanStatusEnum.ERROR.getCode());
            uw.set("error_desc", dto.getErrorDesc());
            if (!update(uw)) {
                throw new BusinessException("任务状态已变更，请刷新后重试");
            }
        } finally {
            lockUtil.unlock(lock);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reassignTask(CleanTaskAssignDTO dto) {
        CleanTask task = getById(dto.getTaskId());
        if (task == null) {
            throw new BusinessException("任务不存在");
        }

        CleanStatusEnum current = CleanStatusEnum.fromCode(task.getStatus());
        if (!current.canTransitTo(CleanStatusEnum.ASSIGNED.getCode())) {
            throw new BusinessException("当前状态[" + current.getDesc() + "]不允许重新分配");
        }

        User cleaner = userService.getById(dto.getCleanerId());
        if (cleaner == null) {
            throw new BusinessException("保洁员不存在");
        }

        UpdateWrapper<CleanTask> uw = new UpdateWrapper<>();
        uw.eq("id", dto.getTaskId());
        uw.eq("status", task.getStatus());
        uw.set("status", CleanStatusEnum.ASSIGNED.getCode());
        uw.set("cleaner_id", dto.getCleanerId());
        uw.set("assign_time", LocalDateTime.now());
        uw.set("error_desc", null);
        if (!update(uw)) {
            throw new BusinessException("任务状态已变更，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int aiGenerateTasks(AiCleanGenerateDTO dto) {
        List<String> roomNums = dto.getRoomNums();
        if (roomNums == null || roomNums.isEmpty()) {
            return 0;
        }

        int count = 0;
        for (String roomNum : roomNums) {
            LambdaQueryWrapper<Room> roomWp = new LambdaQueryWrapper<>();
            roomWp.eq(Room::getRoomNum, roomNum);
            Room room = roomService.getOne(roomWp);
            if (room == null) {
                log.warn("AI生成任务跳过: 房间不存在 roomNum={}", roomNum);
                continue;
            }
            if (RoomStatusEnum.OCCUPIED.getCode().equals(room.getStatus())) {
                log.warn("AI生成任务跳过: 房间入住中 roomNum={}", roomNum);
                continue;
            }

            CleanTask task = new CleanTask();
            task.setRoomId(room.getId());
            task.setRoomNum(room.getRoomNum());
            task.setStatus(CleanStatusEnum.PENDING_ASSIGN.getCode());
            task.setCreateTime(LocalDateTime.now());
            save(task);
            count++;
        }
        return count;
    }

    private CleanTaskVO toVO(CleanTask task) {
        CleanTaskVO vo = new CleanTaskVO();
        vo.setId(task.getId());
        vo.setRoomId(task.getRoomId());
        vo.setRoomNum(task.getRoomNum());
        vo.setCleanerId(task.getCleanerId());
        vo.setStatus(task.getStatus());
        vo.setStatusDesc(CleanStatusEnum.getDescByCode(task.getStatus()));
        vo.setAssignTime(task.getAssignTime());
        vo.setStartTime(task.getStartTime());
        vo.setFinishTime(task.getFinishTime());
        vo.setErrorDesc(task.getErrorDesc());
        vo.setCreateTime(task.getCreateTime());

        if (task.getCleanerId() != null) {
            User cleaner = userService.getById(task.getCleanerId());
            if (cleaner != null) {
                vo.setCleanerName(cleaner.getUsername());
            }
        }
        return vo;
    }

    private Page<CleanTaskVO> convertToVOPage(Page<CleanTask> page) {
        if (page.getRecords().isEmpty()) {
            return new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        }

        Set<Long> cleanerIds = page.getRecords().stream()
                .map(CleanTask::getCleanerId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, String> cleanerNameMap = Map.of();
        if (!cleanerIds.isEmpty()) {
            cleanerNameMap = userService.listByIds(cleanerIds).stream()
                    .collect(Collectors.toMap(User::getId, u -> u.getUsername() != null ? u.getUsername() : ""));
        }

        Map<Long, String> finalCleanerNameMap = cleanerNameMap;
        Page<CleanTaskVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(page.getRecords().stream().map(t -> {
            CleanTaskVO vo = toVO(t);
            vo.setCleanerName(finalCleanerNameMap.getOrDefault(t.getCleanerId(), ""));
            return vo;
        }).toList());
        return voPage;
    }
}
