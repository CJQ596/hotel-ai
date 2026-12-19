package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.dto.CleanTaskErrorDTO;
import com.hotel.system.service.CleanTaskService;
import com.hotel.system.vo.CleanTaskVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/cleaner")
@Tag(name = "保洁员-任务工作台")
public class CleanerCleanController {

    @Autowired
    private CleanTaskService cleanTaskService;

    @Operation(summary = "获取我的任务列表")
    @RequiresPerm("clean:task:my")
    @GetMapping("/task/my")
    public R<Page<CleanTaskVO>> myTasks(PageQuery pageQuery, @RequestParam(required = false) Integer status) {
        Page<CleanTaskVO> page = cleanTaskService.myTasks(pageQuery, status);
        return R.success(page);
    }

    @Operation(summary = "接单/开始清扫")
    @LogRecord("保洁员接单")
    @RequiresPerm("clean:task:my")
    @PostMapping("/task/accept/{id}")
    public R<Void> acceptTask(@PathVariable Long id) {
        cleanTaskService.acceptTask(id);
        return R.success();
    }

    @Operation(summary = "完成上报")
    @LogRecord("保洁员完成清扫")
    @RequiresPerm("clean:task:my")
    @PostMapping("/task/finish/{id}")
    public R<Void> finishTask(@PathVariable Long id) {
        cleanTaskService.finishTask(id);
        return R.success();
    }

    @Operation(summary = "异常上报")
    @LogRecord("保洁员上报异常")
    @RequiresPerm("clean:task:my")
    @PostMapping("/task/error")
    public R<Void> reportError(@RequestBody CleanTaskErrorDTO dto) {
        cleanTaskService.reportError(dto);
        return R.success();
    }
}
