package com.hotel.system.controller;

import com.hotel.system.common.R;
import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.FoodOrder;
import com.hotel.system.entity.FoodProduct;
import com.hotel.system.service.FoodProductService;
import com.hotel.system.util.UserContext;
import java.util.List;
import com.hotel.system.dto.FoodOrderCreateDTO;
import com.hotel.system.service.FoodOrderService;
import com.hotel.system.vo.FoodOrderDetailVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/user/foodOrder")
@Tag(name = "用户-点餐订单")
public class UserFoodOrderController {

    @Autowired
    private FoodOrderService foodOrderService;

    @Autowired
    private FoodProductService products;

    @GetMapping("/menu")
    public R<List<FoodProduct>> menu() {
        return R.success(products.lambdaQuery().eq(FoodProduct::getStatus, 1).list());
    }

    @GetMapping("/mine")
    public R<List<FoodOrder>> mine() {
        return R.success(foodOrderService.lambdaQuery().eq(FoodOrder::getUserId, UserContext.getUserId())
                .orderByDesc(FoodOrder::getId).last("LIMIT 50").list());
    }

    @Operation(summary = "创建点餐订单")
    @PostMapping("/create")
    public R<String> create(@Valid @RequestBody FoodOrderCreateDTO dto) {
        foodOrderService.createOrder(dto);
        return R.success("下单成功");
    }

    @Operation(summary = "订单详情")
    @GetMapping("/detail/{id}")
    public R<FoodOrderDetailVO> detail(@PathVariable Long id) {
        if (!foodOrderService.lambdaQuery().eq(FoodOrder::getId, id)
                .eq(FoodOrder::getUserId, UserContext.getUserId()).exists()) {
            throw new BusinessException(404, "餐单不存在");
        }
        FoodOrderDetailVO vo = foodOrderService.getOrderDetail(id);
        return R.success(vo);
    }

    @Operation(summary = "模拟支付")
    @PostMapping("/pay/{id}")
    public R<Void> pay(@PathVariable Long id) {
        foodOrderService.payOrder(id);
        return R.success();
    }

    @Operation(summary = "取消订单")
    @PostMapping("/cancel/{id}")
    public R<Void> cancel(@PathVariable Long id) {
        foodOrderService.cancelOrder(id);
        return R.success();
    }
}
