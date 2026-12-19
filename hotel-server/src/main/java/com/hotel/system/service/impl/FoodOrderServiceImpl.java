package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.dto.FoodOrderCreateDTO;
import com.hotel.system.dto.FoodOrderItemDTO;
import com.hotel.system.entity.FoodOrder;
import com.hotel.system.entity.FoodOrderItem;
import com.hotel.system.entity.FoodProduct;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.entity.Room;
import com.hotel.system.service.RoomService;
import com.hotel.system.mapper.RoomOrderMapper;
import com.hotel.system.enums.FoodOrderStatus;
import com.hotel.system.mapper.FoodOrderMapper;
import com.hotel.system.service.FoodOrderItemService;
import com.hotel.system.service.FoodOrderService;
import com.hotel.system.service.FoodProductService;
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
    @org.springframework.beans.factory.annotation.Value("${app.demo.enabled:false}")
    private boolean demoEnabled;
    @Autowired
    private FoodProductService foodProductService;
    @Autowired
    private RoomOrderMapper stays;
    @Autowired
    private RoomService rooms;
    @Autowired
    private MemberPointsService memberPointsService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createOrder(FoodOrderCreateDTO dto) {
        RoomOrder stay = requireStay(dto.getRoomOrderId());
        Room room = rooms.getById(stay.getRoomId());
        if (room == null) throw new BusinessException(409, "在住房间不存在");
        dto.getItems().sort(java.util.Comparator.comparing(FoodOrderItemDTO::getProductId));
        List<FoodOrderItemDTO> items = dto.getItems();
        String orderNo = generateOrderNo();
        Long userId = UserContext.getUserId();

        BigDecimal totalPrice = BigDecimal.ZERO;
        List<FoodOrderItem> itemList = new ArrayList<>();

        for (FoodOrderItemDTO itemDto : items) {
            FoodProduct product = foodProductService.lambdaQuery().eq(FoodProduct::getId, itemDto.getProductId())
                    .eq(FoodProduct::getStatus, 1).last("FOR UPDATE").one();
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

        FoodOrder order = new FoodOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setRoomNum(room.getRoomNum());
        order.setRoomOrderId(stay.getId());
        order.setTotalPrice(totalPrice);
        order.setPayPrice(totalPrice);
        order.setPayStatus(0);
        order.setOrderStatus(FoodOrderStatus.WAIT_PAY.getCode());
        order.setEstimateMinutes(15);
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());

        save(order);
        foodOrderItemService.saveBatch(itemList);
    }

    private RoomOrder requireStay(Long id) {
        RoomOrder stay = stays.selectOne(new LambdaQueryWrapper<RoomOrder>().eq(RoomOrder::getId, id)
                .eq(RoomOrder::getUserId, UserContext.getUserId()).eq(RoomOrder::getOrderStatus, 4).last("FOR UPDATE"));
        if (stay == null) throw new BusinessException(409, "请选择本人的在住订单");
        return stay;
    }

    private FoodOrder locked(Long id, boolean owned) {
        FoodOrder order = lambdaQuery().eq(FoodOrder::getId, id)
                .eq(owned, FoodOrder::getUserId, UserContext.getUserId()).last("FOR UPDATE").one();
        if (order == null) throw new BusinessException(404, "餐单不存在");
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payOrder(Long id) {
        if (!demoEnabled) throw new BusinessException(403, "模拟支付未启用");
        FoodOrder order = locked(id, true);
        if (!order.getOrderStatus().equals(FoodOrderStatus.WAIT_PAY.getCode())) {
            throw new BusinessException("订单状态异常，无法支付");
        }
        requireStay(order.getRoomOrderId());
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
    @Transactional
    public void acceptOrder(Long id) {
        FoodOrder order = locked(id, false);
        if (!order.getOrderStatus().equals(FoodOrderStatus.WAIT_ACCEPT.getCode())) {
            throw new BusinessException("只能对待接单订单进行接单");
        }
        order.setOrderStatus(FoodOrderStatus.DELIVERING.getCode());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);
    }

    @Override
    @Transactional
    public void finishOrder(Long id) {
        FoodOrder order = locked(id, false);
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
        FoodOrder order = locked(id, true);
        if (!order.getOrderStatus().equals(FoodOrderStatus.WAIT_PAY.getCode())) {
            throw new BusinessException("仅待支付餐单可取消");
        }
        order.setOrderStatus(FoodOrderStatus.CANCELLED.getCode());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);

        // 返还库存
        LambdaQueryWrapper<FoodOrderItem> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(FoodOrderItem::getOrderNo, order.getOrderNo());
        List<FoodOrderItem> itemList = foodOrderItemService.list(wrapper);
        for (FoodOrderItem item : itemList) {
            FoodProduct product = foodProductService.lambdaQuery().eq(FoodProduct::getId, item.getProductId()).last("FOR UPDATE").one();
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
