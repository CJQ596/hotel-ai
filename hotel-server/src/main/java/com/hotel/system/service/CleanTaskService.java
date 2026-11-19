package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.common.PageQuery;
import com.hotel.system.dto.AiCleanGenerateDTO;
import com.hotel.system.dto.CleanTaskAssignDTO;
import com.hotel.system.dto.CleanTaskCreateDTO;
import com.hotel.system.dto.CleanTaskErrorDTO;
import com.hotel.system.entity.CleanTask;
import com.hotel.system.vo.CleanTaskVO;

public interface CleanTaskService extends IService<CleanTask> {

    CleanTaskVO createTask(CleanTaskCreateDTO dto);

    void assignTask(CleanTaskAssignDTO dto);

    Page<CleanTaskVO> page(PageQuery pageQuery, Integer status, Long cleanerId);

    Page<CleanTaskVO> myTasks(PageQuery pageQuery);

    void acceptTask(Long taskId);

    void finishTask(Long taskId);

    void reportError(CleanTaskErrorDTO dto);

    void reassignTask(CleanTaskAssignDTO dto);

    int aiGenerateTasks(AiCleanGenerateDTO dto);
}
