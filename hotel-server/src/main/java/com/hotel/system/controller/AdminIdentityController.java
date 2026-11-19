package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.service.UserIdentityService;
import com.hotel.system.vo.AdminIdentityVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-实名审核")
@RestController
@RequestMapping("/admin/identity")
public class AdminIdentityController {

    @Autowired
    private UserIdentityService userIdentityService;

    @RequiresPerm("system:user:manage")
    @Operation(summary = "实名认证审核列表")
    @GetMapping("/page")
    public R<Page<AdminIdentityVO>> page(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int pageNum,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int pageSize,
            @Parameter(description = "认证状态 1未认证 2已认证 3审核中") @RequestParam(required = false) Integer verifyStatus) {

        Page<AdminIdentityVO> page = userIdentityService.pageIdentityList(pageNum, pageSize, verifyStatus);
        return R.success(page);
    }

    @RequiresPerm("system:user:manage")
    @Operation(summary = "审核通过")
    @PostMapping("/approve/{id}")
    public R<String> approve(@PathVariable Long id) {
        userIdentityService.approveIdentity(id);
        return R.success("审核通过");
    }

    @RequiresPerm("system:user:manage")
    @Operation(summary = "审核驳回")
    @PostMapping("/reject/{id}")
    public R<String> reject(@PathVariable Long id) {
        userIdentityService.rejectIdentity(id);
        return R.success("已驳回，用户可重新提交");
    }
}
