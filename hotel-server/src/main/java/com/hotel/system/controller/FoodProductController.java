package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.entity.FoodProduct;

import com.hotel.system.service.FoodProductService;
import com.hotel.system.common.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/food/product")
@Tag(name = "点餐商品管理")
public class FoodProductController {

    @Autowired
    private FoodProductService foodProductService;

    @RequiresPerm("food:manage")
    @GetMapping("/page")
    @Operation(summary = "点餐商品分页列表")
    public R page(PageQuery pageQuery) {
        Page<FoodProduct> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        return R.success(foodProductService.page(page));
    }

    @RequiresPerm("food:manage")
    @PostMapping("/add")
    @Operation(summary = "新增点餐商品")
    @LogRecord("新增点餐商品")
    public R add(@RequestBody FoodProduct product) {
        foodProductService.save(product);
        return R.success();
    }

    @RequiresPerm("food:manage")
    @PutMapping("/update")
    @Operation(summary = "修改点餐商品")
    @LogRecord("修改点餐商品")
    public R update(@RequestBody FoodProduct product) {
        foodProductService.updateById(product);
        return R.success();
    }

    @RequiresPerm("food:manage")
    @DeleteMapping("/delete/{id}")
    @Operation(summary = "删除点餐商品")
    @LogRecord("删除点餐商品")
    public R delete(@PathVariable Long id) {
        foodProductService.removeById(id);
        return R.success();
    }
}