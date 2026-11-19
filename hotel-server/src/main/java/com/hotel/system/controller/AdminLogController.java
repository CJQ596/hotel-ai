package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.service.SysLogService;
import com.hotel.system.vo.LogVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/log")
@Tag(name = "管理员-操作日志")
@RequiredArgsConstructor
public class AdminLogController {

    private final SysLogService sysLogService;

    @Operation(summary = "操作日志分页查询")
    @RequiresPerm("system:log:manage")
    @GetMapping("/page")
    public R<Page<LogVO>> pageLogs(PageQuery pageQuery,
                                   @RequestParam(required = false) String username,
                                   @RequestParam(required = false) String startTime,
                                   @RequestParam(required = false) String endTime) {
        return R.success(sysLogService.pageLogs(pageQuery, username, startTime, endTime));
    }
}
