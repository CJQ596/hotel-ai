package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.common.PageQuery;
import com.hotel.system.dto.CleanTaskAssignDTO;
import com.hotel.system.dto.CleanTaskCreateDTO;
import com.hotel.system.dto.CleanTaskErrorDTO;
import com.hotel.system.entity.CleanTask;
import com.hotel.system.entity.Room;
import com.hotel.system.enums.CleanStatusEnum;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.CleanTaskMapper;
import com.hotel.system.service.CleanTaskService;
import com.hotel.system.service.RoomService;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.CleanTaskVO;
import com.hotel.system.booking.StayDates;
import com.hotel.system.service.CleanerDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Collections;

import static com.hotel.system.enums.CleanStatusEnum.*;

@Service
@RequiredArgsConstructor
@Transactional
public class CleanTaskServiceImpl extends ServiceImpl<CleanTaskMapper, CleanTask> implements CleanTaskService {
    private final RoomService rooms;
    private final CleanerDirectory directory;
    private final JdbcTemplate db;

    @Override
    public CleanTaskVO createTask(CleanTaskCreateDTO dto) {
        Room room = rooms.lambdaQuery().eq(Room::getId, dto.getRoomId()).last("FOR UPDATE").one();
        if (room == null) throw new BusinessException(404, "房间不存在");
        if (!List.of(RoomStatusEnum.FREE.getCode(), RoomStatusEnum.CLEANING.getCode()).contains(room.getStatus())) {
            throw new BusinessException(409, "在住或维修中的房间无法派工");
        }
        if (!lambdaQuery().eq(CleanTask::getRoomId, room.getId()).ne(CleanTask::getStatus, FINISHED.getCode())
                .last("LIMIT 1 FOR UPDATE").list().isEmpty()) {
            throw new BusinessException(409, "房间已有未完成任务");
        }
        room.setStatus(RoomStatusEnum.CLEANING.getCode());
        rooms.updateById(room);
        CleanTask task = new CleanTask();
        task.setRoomId(room.getId());
        task.setRoomNum(room.getRoomNum());
        task.setStatus(PENDING_ASSIGN.getCode());
        task.setCreateTime(LocalDateTime.now(StayDates.ZONE));
        save(task);
        return enrich(List.of(task)).get(0);
    }

    private CleanTask lock(Long id, CleanStatusEnum expected, boolean own) {
        CleanTask task = lambdaQuery().eq(CleanTask::getId, id)
                .eq(own, CleanTask::getCleanerId, UserContext.getUserId()).last("FOR UPDATE").one();
        if (task == null) throw new BusinessException(404, "任务不存在或不属于你");
        if (!expected.getCode().equals(task.getStatus())) throw new BusinessException(409, "任务状态已改变，请刷新");
        return task;
    }

    @Override
    public void assignTask(CleanTaskAssignDTO dto) {
        dispatch(dto, PENDING_ASSIGN);
    }

    @Override
    public void reassignTask(CleanTaskAssignDTO dto) {
        dispatch(dto, ERROR);
    }

    private void dispatch(CleanTaskAssignDTO dto, CleanStatusEnum from) {
        CleanTask task = lock(dto.getTaskId(), from, false);
        if (!directory.eligible(dto.getCleanerId())) throw new BusinessException(400, "请选择有效的保洁员");
        lambdaUpdate().eq(CleanTask::getId, task.getId())
                .set(CleanTask::getStatus, ASSIGNED.getCode()).set(CleanTask::getCleanerId, dto.getCleanerId())
                .set(CleanTask::getAssignTime, LocalDateTime.now(StayDates.ZONE))
                .set(CleanTask::getStartTime, null).update();
    }

    @Override
    public void acceptTask(Long id) {
        CleanTask task = lock(id, ASSIGNED, true);
        task.setStatus(IN_PROGRESS.getCode());
        task.setStartTime(LocalDateTime.now(StayDates.ZONE));
        updateById(task);
    }

    @Override
    public void reportError(CleanTaskErrorDTO dto) {
        CleanTask task = lock(dto.getTaskId(), IN_PROGRESS, true);
        String reason = dto.getErrorDesc();
        if (reason == null || reason.isBlank() || reason.length() > 255) {
            throw new BusinessException(400, "请填写 1 至 255 字的异常说明");
        }
        task.setStatus(ERROR.getCode());
        task.setErrorDesc(reason.strip());
        updateById(task);
    }

    @Override
    public void finishTask(Long id) {
        CleanTask task = lock(id, IN_PROGRESS, true);
        if (!rooms.lambdaUpdate().eq(Room::getId, task.getRoomId())
                .eq(Room::getStatus, RoomStatusEnum.CLEANING.getCode())
                .set(Room::getStatus, RoomStatusEnum.FREE.getCode()).update()) {
            throw new BusinessException(409, "房态已变更，请联系前台");
        }
        task.setStatus(FINISHED.getCode());
        task.setFinishTime(LocalDateTime.now(StayDates.ZONE));
        updateById(task);
    }

    @Override
    public Page<CleanTaskVO> myTasks(PageQuery query, Integer status) {
        Long user = UserContext.getUserId();
        if (user == null) throw new BusinessException(401, "请先登录");
        return page(query, status, user);
    }

    @Override
    public Page<CleanTaskVO> page(PageQuery query, Integer status, Long cleanerId) {
        Page<CleanTask> tasks = lambdaQuery().eq(status != null, CleanTask::getStatus, status)
                .eq(cleanerId != null, CleanTask::getCleanerId, cleanerId)
                .orderByDesc(CleanTask::getId).page(new Page<>(Math.max(1, query.getPageNum()),
                        Math.min(100, Math.max(1, query.getPageSize()))));
        Page<CleanTaskVO> result = new Page<>(tasks.getCurrent(), tasks.getSize(), tasks.getTotal());
        result.setRecords(enrich(tasks.getRecords()));
        return result;
    }

    private List<CleanTaskVO> enrich(List<CleanTask> tasks) {
        if (tasks.isEmpty()) return List.of();
        Map<Long,CleanTaskVO> views = new HashMap<>();
        tasks.forEach(task -> {
            CleanTaskVO view = new CleanTaskVO();
            BeanUtils.copyProperties(task, view);
            view.setStatusDesc(CleanStatusEnum.getDescByCode(task.getStatus()));
            views.put(task.getId(), view);
        });
        String placeholders = String.join(",", Collections.nCopies(tasks.size(), "?"));
        db.query("""
            SELECT c.id,r.floor,h.name,u.username FROM clean_task c JOIN room r ON c.room_id=r.id
            JOIN hotel h ON h.id=r.hotel_id LEFT JOIN user u ON u.id=c.cleaner_id
            WHERE c.id IN (""" + placeholders + ")", rs -> {
                CleanTaskVO view = views.get(rs.getLong(1));
                view.setFloor(rs.getInt(2));
                view.setHotelName(rs.getString(3));
                view.setCleanerName(rs.getString(4));
            }, views.keySet().toArray());
        return tasks.stream().map(t -> views.get(t.getId())).toList();
    }
}
