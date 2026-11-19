package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.common.R;
import com.hotel.system.dto.BatchCollectDTO;
import com.hotel.system.service.CollectService;
import com.hotel.system.vo.CollectTagVO;
import com.hotel.system.vo.CollectVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/user/collect")
@Tag(name = "用户-收藏")
public class UserCollectController {

    @Autowired
    private CollectService collectService;

    @Operation(summary = "收藏/取消收藏（toggle）")
    @PostMapping("/toggle/{roomTypeId}")
    public R<Map<String, Object>> toggle(@PathVariable Long roomTypeId) {
        boolean collected = collectService.toggleCollect(roomTypeId);
        return R.success(Map.of("collected", collected));
    }

    @Operation(summary = "是否已收藏")
    @GetMapping("/check/{roomTypeId}")
    public R<Map<String, Object>> check(@PathVariable Long roomTypeId) {
        boolean collected = collectService.isCollected(roomTypeId);
        return R.success(Map.of("collected", collected));
    }

    @Operation(summary = "我的收藏列表（支持标签筛选）")
    @GetMapping("/page")
    public R<Page<CollectVO>> page(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String tag) {
        Page<CollectVO> page = collectService.pageMyCollects(pageNum, pageSize, tag);
        return R.success(page);
    }

    @Operation(summary = "修改收藏标签")
    @PutMapping("/tag/{collectId}")
    public R<String> updateTag(@PathVariable Long collectId, @RequestParam String tagName) {
        collectService.updateTag(collectId, tagName);
        return R.success("标签修改成功");
    }

    @Operation(summary = "批量删除收藏")
    @PostMapping("/batch-delete")
    public R<String> batchDelete(@Valid @RequestBody BatchCollectDTO dto) {
        collectService.batchDelete(dto.getIds());
        return R.success("批量删除成功");
    }

    @Operation(summary = "批量修改标签")
    @PostMapping("/batch-tag")
    public R<String> batchUpdateTag(@Valid @RequestBody BatchCollectDTO dto) {
        if (dto.getTagName() == null || dto.getTagName().isBlank()) {
            return R.error("标签名不能为空");
        }
        collectService.batchUpdateTag(dto.getIds(), dto.getTagName());
        return R.success("批量修改标签成功");
    }

    @Operation(summary = "创建自定义标签")
    @PostMapping("/tag/create")
    public R<String> createTag(@RequestParam String tagName) {
        if (tagName == null || tagName.isBlank()) {
            return R.error("标签名不能为空");
        }
        collectService.createTag(tagName);
        return R.success("标签创建成功");
    }

    @Operation(summary = "删除标签")
    @DeleteMapping("/tag")
    public R<String> deleteTag(@RequestParam String tagName) {
        collectService.deleteTag(tagName);
        return R.success("标签已删除，相关收藏已归为默认");
    }

    @Operation(summary = "我的标签列表（含各标签收藏数）")
    @GetMapping("/tags")
    public R<List<CollectTagVO>> tags() {
        List<CollectTagVO> tags = collectService.myTags();
        return R.success(tags);
    }
}
