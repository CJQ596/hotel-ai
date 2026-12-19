package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.common.R;
import com.hotel.system.dto.OrderCreateDTO;
import com.hotel.system.dto.PointsDeductDTO;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.OrderDetailVO;
import com.hotel.system.vo.OrderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/user/order")
@Tag(name = "用户-订单管理")
public class UserOrderController {

    @Autowired
    private RoomOrderService roomOrderService;

    @Operation(summary = "创建订单")
    @PostMapping("/create")
    public R<String> create(@Valid @RequestBody OrderCreateDTO dto) {
        Long userId = UserContext.getUserId();
        String orderNo = roomOrderService.createOrder(userId, dto);
        return R.success("下单成功", orderNo);
    }

    @Operation(summary = "我的订单分页")
    @GetMapping("/page")
    public R<Page<OrderVO>> page(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) Integer orderStatus) {
        Long userId = UserContext.getUserId();
        Page<OrderVO> page = roomOrderService.pageUserOrders(userId, pageNum, pageSize, orderStatus);
        return R.success(page);
    }

    @Operation(summary = "订单详情")
    @GetMapping("/detail/{id}")
    public R<OrderDetailVO> detail(@PathVariable Long id) {
        OrderDetailVO vo = roomOrderService.getOrderDetail(id, UserContext.getUserId());
        return R.success(vo);
    }

    @PostMapping("/refund/{id}")
    public R<Void> refund(@PathVariable Long id) {
        roomOrderService.refundOrder(id, UserContext.getUserId());
        return R.success();
    }

    @Operation(summary = "取消订单")
    @PostMapping("/cancel/{id}")
    public R<Void> cancel(@PathVariable Long id) {
        roomOrderService.cancelOrder(id, UserContext.getUserId());
        return R.success();
    }

    @Operation(summary = "模拟支付")
    @PostMapping("/pay/{id}")
    public R<Void> pay(@PathVariable Long id) {
        roomOrderService.payOrder(id, UserContext.getUserId());
        return R.success();
    }

    @Operation(summary = "模拟支付（含积分抵扣）")
    @PostMapping("/pay/{id}/points")
    public R<Void> payWithPoints(@PathVariable Long id,
                                  @RequestBody PointsDeductDTO dto) {
        roomOrderService.payOrderWithPoints(id, UserContext.getUserId(), dto.getUsePoints());
        return R.success();
    }
}
