package com.hotel.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.entity.RoomType;
import com.hotel.system.service.RoomTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/roomType")
@Tag(name = "管理员-房型管理")
public class RoomTypeController {

    @Autowired
    private RoomTypeService roomTypeService;

    @RequiresPerm("room:type:manage")
    @Operation(summary = "分页获取房型列表")
    @GetMapping("/page")
    public R<Page<RoomType>> page(
            PageQuery pageQuery,
            @RequestParam(required = false) String typeName,
            @RequestParam(required = false) Integer status
            ){
        Page<RoomType> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<RoomType> wrapper = new LambdaQueryWrapper<>();

        wrapper.like(typeName != null && !typeName.isBlank(), RoomType::getTypeName, typeName)
                .eq(status != null, RoomType::getStatus, status)
                .orderByDesc(RoomType::getCreateTime);
        Page<RoomType> result = roomTypeService.page(page, wrapper);
        return R.success("操作成功", result);
    }

    @RequiresPerm("room:type:manage")
    @Operation(summary = "新增房型")
    @PostMapping("/save")
    public R<Void> save(@RequestBody RoomType roomType){
        roomTypeService.save(roomType);
        return R.success();
    }

    @RequiresPerm("room:type:manage")
    @Operation(summary = "更新房型")
    @PutMapping("/update")
    public R<Void> update(@RequestBody RoomType roomType){
        roomTypeService.updateById(roomType);
        return R.success();
    }

    @RequiresPerm("room:type:manage")
    @Operation(summary = "删除房型")
    @DeleteMapping("/delete/{id}")
    public R<Void> delete(@PathVariable("id") Long id){
        roomTypeService.removeById(id);
        return R.success();
    }

    @RequiresPerm("room:type:manage")
    @Operation(summary = "批量删除房型")
    @DeleteMapping("/batchDelete")
    public R<Void> batchDelete(@RequestBody List<Long> idList) {
        roomTypeService.removeByIds(idList);
        return R.success();
    }

    @RequiresPerm("room:type:manage")
    @Operation(summary = "获取上架房型列表")
    @GetMapping("/list/enable")
    public R<List<RoomType>> listEnable() {
        LambdaQueryWrapper<RoomType> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomType::getStatus, 1);
        List<RoomType> list = roomTypeService.list(wrapper);
        return R.success(list);
    }

}
