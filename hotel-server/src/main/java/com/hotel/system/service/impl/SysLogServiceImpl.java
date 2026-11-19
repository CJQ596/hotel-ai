package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.common.PageQuery;
import com.hotel.system.entity.SysLog;
import com.hotel.system.mapper.SysLogMapper;
import com.hotel.system.service.SysLogService;
import com.hotel.system.vo.LogVO;
import org.springframework.beans.BeanUtils;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class SysLogServiceImpl extends ServiceImpl<SysLogMapper, SysLog> implements SysLogService {

    @Override
    @Async
    public void saveLog(SysLog log) {
        this.save(log);
    }

    @Override
    public void saveLogBatch(List<SysLog> logs) {
        if (logs != null && !logs.isEmpty()) {
            saveBatch(logs);
        }
    }

    @Override
    public Page<LogVO> pageLogs(PageQuery pageQuery, String username, String startTime, String endTime) {
        LambdaQueryWrapper<SysLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(username)) {
            wrapper.like(SysLog::getUsername, username);
        }
        if (StringUtils.hasText(startTime)) {
            wrapper.ge(SysLog::getCreateTime, LocalDateTime.parse(startTime));
        }
        if (StringUtils.hasText(endTime)) {
            wrapper.le(SysLog::getCreateTime, LocalDateTime.parse(endTime));
        }
        wrapper.orderByDesc(SysLog::getCreateTime);

        Page<SysLog> page = page(new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper);
        List<LogVO> voList = page.getRecords().stream().map(log -> {
            LogVO vo = new LogVO();
            BeanUtils.copyProperties(log, vo);
            return vo;
        }).collect(Collectors.toList());

        Page<LogVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }
}
