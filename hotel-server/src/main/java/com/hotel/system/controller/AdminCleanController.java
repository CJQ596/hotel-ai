package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.dto.AiCleanGenerateDTO;
import com.hotel.system.dto.CleanTaskAssignDTO;
import com.hotel.system.dto.CleanTaskCreateDTO;
import com.hotel.system.service.CleanTaskService;
import com.hotel.system.vo.CleanTaskVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/clean")
@Tag(name = "管理员-保洁任务管理")
public class AdminCleanController {

    @Autowired
    private CleanTaskService cleanTaskService;

    @Operation(summary = "手动创建清扫任务")
    @LogRecord("创建清扫任务")
    @RequiresPerm("clean:task:manage")
    @PostMapping("/task/create")
    public R<CleanTaskVO> createTask(@RequestBody CleanTaskCreateDTO dto) {
        CleanTaskVO vo = cleanTaskService.createTask(dto);
        return R.success(vo);
    }

    @Operation(summary = "分配任务给保洁员")
    @LogRecord("分配保洁任务")
    @RequiresPerm("clean:task:manage")
    @PostMapping("/task/assign")
    public R<Void> assignTask(@RequestBody CleanTaskAssignDTO dto) {
        cleanTaskService.assignTask(dto);
        return R.success();
    }

    @Operation(summary = "重新分配异常任务")
    @LogRecord("重新分配保洁任务")
    @RequiresPerm("clean:task:manage")
    @PostMapping("/task/reassign")
    public R<Void> reassignTask(@RequestBody CleanTaskAssignDTO dto) {
        cleanTaskService.reassignTask(dto);
        return R.success();
    }

    @Operation(summary = "保洁任务分页列表")
    @RequiresPerm("clean:task:manage")
    @GetMapping("/task/page")
    public R<Page<CleanTaskVO>> page(PageQuery pageQuery,
                                     @RequestParam(required = false) Integer status,
                                     @RequestParam(required = false) Long cleanerId) {
        Page<CleanTaskVO> page = cleanTaskService.page(pageQuery, status, cleanerId);
        return R.success(page);
    }

    @Operation(summary = "AI自动生成清扫任务（预留）")
    @LogRecord("AI生成清扫任务")
    @RequiresPerm("clean:task:ai")
    @PostMapping("/ai-generate")
    public R<String> aiGenerate(@RequestBody AiCleanGenerateDTO dto) {
        int count = cleanTaskService.aiGenerateTasks(dto);
        return R.success("成功生成 " + count + " 条清扫任务");
    }
}
