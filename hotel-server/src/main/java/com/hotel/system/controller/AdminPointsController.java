package com.hotel.system.controller;

import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.service.MemberPointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/points")
@Tag(name = "管理员-积分管理")
public class AdminPointsController {

    @Autowired
    private MemberPointsService memberPointsService;

    @RequiresPerm("system:points:manage")
    @Operation(summary = "手动触发年度积分过期（测试用）")
    @PostMapping("/expire")
    public R<String> manualExpire(@RequestParam(defaultValue = "500") int batchSize) {
        int total = memberPointsService.processAnnualExpiration(batchSize);
        return R.success("过期处理完成，共过期 " + total + " 积分");
    }

    @RequiresPerm("system:points:manage")
    @Operation(summary = "刷新指定等级折扣缓存")
    @PostMapping("/refreshDiscount/{levelId}")
    public R<Void> refreshDiscount(@PathVariable Long levelId) {
        memberPointsService.refreshDiscountCache(levelId);
        return R.success();
    }

    @RequiresPerm("system:points:manage")
    @Operation(summary = "检查用户升级")
    @PostMapping("/checkUpgrade/{userId}")
    public R<Void> checkUpgrade(@PathVariable Long userId) {
        memberPointsService.checkAndUpgrade(userId);
        return R.success();
    }
}
