package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.dto.FoodOrderCreateDTO;
import com.hotel.system.dto.FoodOrderItemDTO;
import com.hotel.system.entity.FoodOrder;
import com.hotel.system.entity.FoodOrderItem;
import com.hotel.system.entity.FoodProduct;
import com.hotel.system.entity.HotelCustomer;
import com.hotel.system.enums.FoodOrderStatus;
import com.hotel.system.mapper.FoodOrderMapper;
import com.hotel.system.service.FoodOrderItemService;
import com.hotel.system.service.FoodOrderService;
import com.hotel.system.service.FoodProductService;
import com.hotel.system.service.HotelCustomerService;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.FoodOrderDetailVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class FoodOrderServiceImpl extends ServiceImpl<FoodOrderMapper, FoodOrder>
        implements FoodOrderService {

    @Autowired
    private FoodOrderItemService foodOrderItemService;
    @Autowired
    private FoodProductService foodProductService;
    @Autowired
    private HotelCustomerService hotelCustomerService;
    @Autowired
    private MemberPointsService memberPointsService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createOrder(FoodOrderCreateDTO dto) {
        String roomNum = dto.getRoomNum();
        HotelCustomer customer = hotelCustomerService.getCurrentLiveCustomerByRoom(roomNum);
        if (customer == null) {
            throw new BusinessException("该房间暂无入住顾客，无法下单点餐");
        }

        List<FoodOrderItemDTO> items = dto.getItems();
        String orderNo = generateOrderNo();
        Long userId = UserContext.getUserId();

        BigDecimal totalPrice = BigDecimal.ZERO;
        List<FoodOrderItem> itemList = new ArrayList<>();

        for (FoodOrderItemDTO itemDto : items) {
            FoodProduct product = foodProductService.getById(itemDto.getProductId());
            if (product == null) {
                throw new BusinessException("商品不存在：" + itemDto.getProductId());
            }
            int count = itemDto.getCount() != null ? itemDto.getCount() : 1;
            if (product.getStock() < count) {
                throw new BusinessException("商品【" + product.getName() + "】库存不足");
            }

            product.setStock(product.getStock() - count);
            foodProductService.updateById(product);

            FoodOrderItem item = new FoodOrderItem();
            item.setOrderNo(orderNo);
            item.setProductId(product.getId());
            item.setProductName(product.getName());
            item.setProductPrice(product.getPrice());
            item.setCount(count);
            item.setCreateTime(LocalDateTime.now());
            itemList.add(item);

            totalPrice = totalPrice.add(product.getPrice().multiply(BigDecimal.valueOf(count)));
        }

        foodOrderItemService.saveBatch(itemList);

        FoodOrder order = new FoodOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setRoomNum(roomNum);
        order.setTotalPrice(totalPrice);
        order.setPayPrice(totalPrice);
        order.setPayStatus(0);
        order.setOrderStatus(FoodOrderStatus.WAIT_PAY.getCode());
        order.setEstimateMinutes(15);
        order.setCustomerName(customer.getCustomerName());
        order.setCustomerPhone(customer.getCustomerPhone());
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());

        save(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payOrder(Long id) {
        FoodOrder order = getById(id);
        if (!order.getOrderStatus().equals(FoodOrderStatus.WAIT_PAY.getCode())) {
            throw new BusinessException("订单状态异常，无法支付");
        }
        order.setPayStatus(1);
        order.setOrderStatus(FoodOrderStatus.WAIT_ACCEPT.getCode());
        order.setPayTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);

        memberPointsService.initUserMember(order.getUserId());
        int earnedPoints = order.getPayPrice().intValue();
        memberPointsService.earnPoints(order.getUserId(), earnedPoints,
                "点餐支付赠送积分 " + order.getOrderNo());
    }

    @Override
    public void acceptOrder(Long id) {
        FoodOrder order = getById(id);
        if (!order.getOrderStatus().equals(FoodOrderStatus.WAIT_ACCEPT.getCode())) {
            throw new BusinessException("只能对待接单订单进行接单");
        }
        order.setOrderStatus(FoodOrderStatus.DELIVERING.getCode());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);
    }

    @Override
    public void finishOrder(Long id) {
        FoodOrder order = getById(id);
        if (!order.getOrderStatus().equals(FoodOrderStatus.DELIVERING.getCode())) {
            throw new BusinessException("只有配送中的订单才能标记已送达");
        }
        order.setOrderStatus(FoodOrderStatus.FINISHED.getCode());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long id) {
        FoodOrder order = getById(id);
        if (order.getOrderStatus().equals(FoodOrderStatus.FINISHED.getCode())) {
            throw new BusinessException("已送达订单无法取消");
        }
        order.setOrderStatus(FoodOrderStatus.CANCELLED.getCode());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);

        // 返还库存
        LambdaQueryWrapper<FoodOrderItem> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(FoodOrderItem::getOrderNo, order.getOrderNo());
        List<FoodOrderItem> itemList = foodOrderItemService.list(wrapper);
        for (FoodOrderItem item : itemList) {
            FoodProduct product = foodProductService.getById(item.getProductId());
            if (product != null) {
                product.setStock(product.getStock() + item.getCount());
                foodProductService.updateById(product);
            }
        }
    }

    @Override
    public FoodOrderDetailVO getOrderDetail(Long id) {
        FoodOrder order = getById(id);
        if (order == null) throw new BusinessException("订单不存在");

        LambdaQueryWrapper<FoodOrderItem> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(FoodOrderItem::getOrderNo, order.getOrderNo());
        List<FoodOrderItem> items = foodOrderItemService.list(wrapper);

        FoodOrderDetailVO vo = new FoodOrderDetailVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setRoomNum(order.getRoomNum());
        vo.setCustomerName(order.getCustomerName());
        vo.setCustomerPhone(order.getCustomerPhone());
        vo.setTotalPrice(order.getTotalPrice());
        vo.setPayPrice(order.getPayPrice());
        vo.setPayStatus(order.getPayStatus());
        vo.setPayStatusDesc(order.getPayStatus() == 1 ? "已支付" : "未支付");
        vo.setOrderStatus(order.getOrderStatus());
        vo.setOrderStatusDesc(FoodOrderStatus.getDescByCode(order.getOrderStatus()));
        vo.setDeliveryTime(order.getEstimateMinutes());
        vo.setItems(items);
        vo.setPayTime(order.getPayTime());
        vo.setCreateTime(order.getCreateTime());
        vo.setUpdateTime(order.getUpdateTime());
        return vo;
    }

    private String generateOrderNo() {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        int rand = ThreadLocalRandom.current().nextInt(1000, 9999);
        return "FO" + ts + rand;
    }
}
