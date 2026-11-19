package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.common.PageQuery;
import com.hotel.system.entity.SysLog;
import com.hotel.system.vo.LogVO;

import java.util.List;

public interface SysLogService extends IService<SysLog> {

    void saveLog(SysLog log);

    void saveLogBatch(List<SysLog> logs);

    Page<LogVO> pageLogs(PageQuery pageQuery, String username, String startTime, String endTime);
}
