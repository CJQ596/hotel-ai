package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.common.BusinessException;
import com.hotel.system.dto.OrderCreateDTO;
import com.hotel.system.entity.MemberLevel;
import com.hotel.system.entity.OrderRoomHold;
import com.hotel.system.entity.Payment;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.entity.RoomType;
import com.hotel.system.entity.User;
import com.hotel.system.entity.UserMember;
import com.hotel.system.enums.OrderStatusEnum;
import com.hotel.system.enums.PayStatusEnum;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.MemberLevelMapper;
import com.hotel.system.mapper.OrderRoomHoldMapper;
import com.hotel.system.mapper.RoomOrderMapper;
import com.hotel.system.mapper.RoomTypeInventoryMapper;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.mapper.UserMemberMapper;
import com.hotel.system.service.HotelCustomerService;
import com.hotel.system.service.HotelService;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.service.PaymentService;
import com.hotel.system.service.RoomInventoryService;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.RoomTypeService;
import com.hotel.system.util.RedisUtil;
import com.hotel.system.vo.OrderDetailVO;
import com.hotel.system.vo.OrderVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 房间订单服务。
 *
 * <p><b>库存一致性模型</b>：{@code room_type_inventory} 是唯一真源，占用通过
 * {@code UPDATE ... WHERE booked < total} 的行锁语义完成，Redis 不参与扣减，
 * 因此不需要分布式锁。订单占用哪些天由 {@code order_room_hold} 逐日记录，
 * 取消/超时时按行释放，天然支持任意日期区间。
 *
 * <p><b>物理房间</b>：下单只锁房型库存，{@code room_id} 在支付成功或办理入住时
 * 才分配（表注释「支付后写入」）。{@code room.status} 只表达当下物理状态
 * （空闲/在住/清扫/维修），不表达「被预订」。
 */
@Slf4j
@Service
public class RoomOrderServiceImpl
        extends ServiceImpl<RoomOrderMapper, RoomOrder>
        implements RoomOrderService {

    private static final String DISCOUNT_KEY_PREFIX = "hotel:member:discount:";
    private static final String ORDER_SEQ_KEY_PREFIX = "hotel:order:seq:";

    /** 单次预订上限，防止一次占满整年库存 */
    private static final int MAX_NIGHTS = 30;
    /** 库存行预热窗口（天） */
    private static final int INVENTORY_WINDOW_DAYS = 365;
    /** 订单号序列 key 的存活时间（天） */
    private static final long SEQ_KEY_TTL_DAYS = 2L;

    @Autowired
    private RoomTypeService roomTypeService;
    @Autowired
    private RoomService roomService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private HotelService hotelService;
    @Autowired
    private HotelCustomerService hotelCustomerService;
    @Autowired
    private UserMemberMapper userMemberMapper;
    @Autowired
    private MemberLevelMapper memberLevelMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private RedisUtil redisUtil;
    @Autowired
    private MemberPointsService memberPointsService;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private RoomTypeInventoryMapper inventoryMapper;
    @Autowired
    private OrderRoomHoldMapper holdMapper;
    @Autowired
    private RoomInventoryService inventoryService;

    // ==================== 创建订单 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createOrder(Long userId, OrderCreateDTO dto) {
        LocalDate checkIn = dto.getCheckIn();
        LocalDate checkOut = dto.getCheckOut();
        if (checkIn == null || checkOut == null) {
            throw new BusinessException(400, "入住/退房日期不能为空");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new BusinessException(400, "退房日期必须晚于入住日期");
        }
        if (checkIn.isBefore(LocalDate.now())) {
            throw new BusinessException(400, "入住日期不能早于今天");
        }

        long days = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (days > MAX_NIGHTS) {
            throw new BusinessException(400, "单次预订不能超过 " + MAX_NIGHTS + " 晚");
        }

        RoomType roomType = roomTypeService.getById(dto.getRoomTypeId());
        if (roomType == null || roomType.getStatus() == null || roomType.getStatus() != 1) {
            throw new BusinessException(404, "房型不存在或已下架");
        }

        // 住宿区间按 [checkIn, checkOut) 展开：住一晚只占一天
        List<LocalDate> nights = checkIn.datesUntil(checkOut).collect(Collectors.toList());

        int total = inventoryService.countSellableRooms(roomType.getId());
        if (total <= 0) {
            throw new BusinessException(409, "该房型暂无可售房间");
        }
        inventoryMapper.ensureRows(roomType.getId(), nights, total);

        // 逐日占用。任一天满房即抛异常，整单（含已占用的前几天）随事务回滚。
        // 日期按升序占用，多个订单的加锁顺序一致，可避免交叉死锁。
        for (LocalDate bizDate : nights) {
            if (inventoryMapper.tryBook(roomType.getId(), bizDate) == 0) {
                throw new BusinessException(409,
                        bizDate + " 已满房，请调整入住日期或选择其他房型");
            }
        }

        BigDecimal totalPrice = roomType.getPrice().multiply(BigDecimal.valueOf(days));
        BigDecimal discount = getMemberDiscount(userId);
        BigDecimal payPrice = totalPrice.multiply(discount).setScale(2, RoundingMode.HALF_UP);

        String orderNo = nextOrderNo();
        RoomOrder order = new RoomOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setRoomTypeId(roomType.getId());
        // 不锁物理房间：room_id 在支付成功或办理入住时分配
        order.setRoomId(null);
        order.setRentType(dto.getRentType() != null ? dto.getRentType() : "日租");
        order.setCheckIn(checkIn);
        order.setCheckOut(checkOut);
        order.setDays((int) days);
        order.setTotalPrice(totalPrice);
        order.setPayPrice(payPrice);
        order.setOrderStatus(OrderStatusEnum.WAIT_PAY.getCode());
        order.setPayStatus(PayStatusEnum.UNPAID.getCode());
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        save(order);

        holdMapper.insertBatch(orderNo, roomType.getId(), nights);
        paymentService.createPayment(orderNo, userId, totalPrice, payPrice, 0);

        log.info("订单创建成功: orderNo={}, userId={}, roomTypeId={}, {}~{} ({}晚), totalPrice={}, payPrice={}",
                orderNo, userId, roomType.getId(), checkIn, checkOut, days, totalPrice, payPrice);
        return orderNo;
    }

    // ==================== 支付 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payOrder(Long orderId) {
        doPay(orderId, null);
    }

    private void doPay(Long orderId, Long userId) {
        RoomOrder order = getById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (!markPaid(orderId, userId, null)) {
            throw new BusinessException(409, "订单不可支付");
        }

        tryAssignRoom(orderId, order.getRoomTypeId());
        paymentService.markPaid(order.getOrderNo(), "SIM" + System.currentTimeMillis());
        memberPointsService.initUserMember(order.getUserId());
        BigDecimal paidPrice = order.getPayPrice() != null ? order.getPayPrice() : order.getTotalPrice();
        memberPointsService.earnPoints(order.getUserId(), paidPrice.intValue(),
                "订单支付赠送积分 " + order.getOrderNo());
        log.info("订单支付成功: orderNo={}", order.getOrderNo());
    }

    private boolean markPaid(Long orderId, Long userId, BigDecimal payPrice) {
        LambdaUpdateWrapper<RoomOrder> uw = new LambdaUpdateWrapper<>();
        uw.eq(RoomOrder::getId, orderId)
                .eq(RoomOrder::getOrderStatus, OrderStatusEnum.WAIT_PAY.getCode())
                .set(RoomOrder::getOrderStatus, OrderStatusEnum.PAID_CONFIRM.getCode())
                .set(RoomOrder::getPayStatus, PayStatusEnum.PAID.getCode())
                .set(RoomOrder::getPayTime, LocalDateTime.now())
                .set(RoomOrder::getUpdateTime, LocalDateTime.now());
        if (payPrice != null) {
            uw.set(RoomOrder::getPayPrice, payPrice);
        }
        if (userId != null) {
            uw.eq(RoomOrder::getUserId, userId);
        }
        return update(uw);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payOrderWithPoints(Long orderId, Integer usePoints) {
        doPayWithPoints(orderId, null, usePoints);
    }

    private void doPayWithPoints(Long orderId, Long userId, Integer usePoints) {
        RoomOrder order = getById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }

        if (usePoints == null || usePoints <= 0) {
            doPay(orderId, userId);
            return;
        }

        // 积分抵扣（100积分=1元）
        BigDecimal pointsDiscount = BigDecimal.valueOf(usePoints)
                .divide(BigDecimal.valueOf(MemberPointsService.POINTS_PER_YUAN), 2,
                        java.math.RoundingMode.DOWN);
        BigDecimal maxDiscount = order.getTotalPrice();
        if (pointsDiscount.compareTo(maxDiscount) > 0) {
            pointsDiscount = maxDiscount;
            usePoints = maxDiscount.multiply(BigDecimal.valueOf(MemberPointsService.POINTS_PER_YUAN)).intValue();
        }
        BigDecimal payPrice = order.getTotalPrice().subtract(pointsDiscount);

        if (!markPaid(orderId, userId, payPrice)) {
            throw new BusinessException(409, "订单不可支付");
        }

        try {
            memberPointsService.deductPoints(order.getUserId(), usePoints,
                    "支付抵扣 " + order.getOrderNo());
        } catch (Exception e) {
            throw new BusinessException("积分抵扣失败：" + e.getMessage());
        }

        try {
            Payment existingPayment = paymentService.getByOrderNo(order.getOrderNo());
            if (existingPayment != null) {
                existingPayment.setPayAmount(payPrice);
                existingPayment.setPointsUsed(usePoints);
                paymentService.updateById(existingPayment);
            }
            tryAssignRoom(orderId, order.getRoomTypeId());
            paymentService.markPaid(order.getOrderNo(), "SIM" + System.currentTimeMillis());

            memberPointsService.initUserMember(order.getUserId());
            memberPointsService.earnPoints(order.getUserId(), payPrice.intValue(),
                    "订单支付赠送积分 " + order.getOrderNo());
        } catch (Exception e) {
            memberPointsService.refundPoints(order.getUserId(), usePoints,
                    "支付失败退回 " + order.getOrderNo());
            if (e instanceof BusinessException be) {
                throw be;
            }
            throw new BusinessException("支付失败：" + e.getMessage());
        }
        log.info("订单支付成功(含积分抵扣): orderNo={}, usePoints={}, payPrice={}",
                order.getOrderNo(), usePoints, payPrice);
    }

    // ==================== 取消订单 ====================

    @Override
    public void cancelOrder(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException(404, "订单不存在");
        doCancel(order);
    }

    @Override
    public void cancelOrder(String orderNo) {
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomOrder::getOrderNo, orderNo);
        RoomOrder order = getOne(wrapper, false);
        if (order == null) throw new BusinessException(404, "订单不存在");
        doCancel(order);
    }

    // ==================== 用户侧（带归属校验） ====================

    @Override
    public OrderDetailVO getOrderDetail(Long orderId, Long userId) {
        requireOwnedOrder(orderId, userId);
        return getOrderDetail(orderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payOrder(Long orderId, Long userId) {
        requireOwnedOrder(orderId, userId);
        doPay(orderId, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payOrderWithPoints(Long orderId, Long userId, Integer usePoints) {
        requireOwnedOrder(orderId, userId);
        doPayWithPoints(orderId, userId, usePoints);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long orderId, Long userId) {
        RoomOrder order = requireOwnedOrder(orderId, userId);
        if (!OrderStatusEnum.WAIT_PAY.getCode().equals(order.getOrderStatus())) {
            throw new BusinessException(409, "仅待支付订单可取消");
        }
        doCancel(order);
    }

    private RoomOrder requireOwnedOrder(Long orderId, Long userId) {
        RoomOrder order = getById(orderId);
        if (order == null || !order.getUserId().equals(userId)) {
            throw new BusinessException(404, "订单不存在");
        }
        return order;
    }

    /**
     * 取消订单：状态用「比较并交换」的方式改，只有真正改成功的那一次才释放库存，
     * 因此重复调用（用户连点 / 定时任务与用户同时取消）不会重复归还。
     */
    private void doCancel(RoomOrder order) {
        Integer statusBefore = order.getOrderStatus();
        if (OrderStatusEnum.CANCEL.getCode().equals(statusBefore)
                || OrderStatusEnum.FINISH.getCode().equals(statusBefore)
                || OrderStatusEnum.REFUND.getCode().equals(statusBefore)) {
            throw new BusinessException(409, "当前订单状态无法取消");
        }

        boolean changed = lambdaUpdate()
                .eq(RoomOrder::getId, order.getId())
                .eq(RoomOrder::getOrderStatus, statusBefore)
                .set(RoomOrder::getOrderStatus, OrderStatusEnum.CANCEL.getCode())
                .set(RoomOrder::getCancelTime, LocalDateTime.now())
                .set(RoomOrder::getUpdateTime, LocalDateTime.now())
                .update();
        if (!changed) {
            throw new BusinessException(409, "订单状态已变更，请刷新后重试");
        }

        releaseHolds(order.getOrderNo());
        releasePhysicalRoom(order, statusBefore);
        log.info("订单已取消: orderNo={}, 原状态={}", order.getOrderNo(), statusBefore);
    }

    /** 按 order_room_hold 逐日归还库存；明细删掉后再调用不会重复归还。 */
    private void releaseHolds(String orderNo) {
        List<OrderRoomHold> holds = holdMapper.selectByOrderNo(orderNo);
        if (holds.isEmpty()) {
            log.warn("订单无占用明细，跳过库存归还: orderNo={}", orderNo);
            return;
        }
        for (OrderRoomHold hold : holds) {
            inventoryMapper.release(hold.getRoomTypeId(), hold.getBizDate());
        }
        holdMapper.deleteByOrderNo(orderNo);
        log.info("已归还库存: orderNo={}, 天数={}", orderNo, holds.size());
    }

    private void releasePhysicalRoom(RoomOrder order, Integer statusBefore) {
        if (order.getRoomId() == null) return;
        // 已入住过的订单取消，房间状态交给保洁流程处理，不直接置为空闲
        if (statusBefore != null && statusBefore >= OrderStatusEnum.CHECK_IN.getCode()) return;
        roomService.lambdaUpdate()
                .eq(Room::getId, order.getRoomId())
                .eq(Room::getStatus, RoomStatusEnum.OCCUPIED.getCode())
                .set(Room::getStatus, RoomStatusEnum.FREE.getCode())
                .set(Room::getUpdateTime, LocalDateTime.now())
                .update();
    }

    // ==================== 入住 / 退房 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkInOrder(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException(404, "订单不存在");
        Integer statusBefore = order.getOrderStatus();
        if (!OrderStatusEnum.PAID_CONFIRM.getCode().equals(statusBefore)
                && !OrderStatusEnum.CONFIRMED.getCode().equals(statusBefore)) {
            throw new BusinessException(409, "只有已支付/已确认的订单才能办理入住");
        }

        Long roomId = order.getRoomId();
        if (roomId == null) {
            Room room = findFreeRoom(order.getRoomTypeId());
            if (room == null) {
                throw new BusinessException(409, "该房型暂无空闲房间可办理入住");
            }
            roomId = room.getId();
        }

        boolean changed = lambdaUpdate()
                .eq(RoomOrder::getId, orderId)
                .eq(RoomOrder::getOrderStatus, statusBefore)
                .set(RoomOrder::getOrderStatus, OrderStatusEnum.CHECK_IN.getCode())
                .set(RoomOrder::getRoomId, roomId)
                .set(RoomOrder::getUpdateTime, LocalDateTime.now())
                .update();
        if (!changed) {
            throw new BusinessException(409, "订单状态已变更，请刷新后重试");
        }

        roomService.lambdaUpdate()
                .eq(Room::getId, roomId)
                .set(Room::getStatus, RoomStatusEnum.OCCUPIED.getCode())
                .set(Room::getUpdateTime, LocalDateTime.now())
                .update();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishOrder(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException(404, "订单不存在");
        if (!OrderStatusEnum.CHECK_IN.getCode().equals(order.getOrderStatus())) {
            throw new BusinessException(409, "只有入住中的订单才能退房完结");
        }

        boolean changed = lambdaUpdate()
                .eq(RoomOrder::getId, orderId)
                .eq(RoomOrder::getOrderStatus, OrderStatusEnum.CHECK_IN.getCode())
                .set(RoomOrder::getOrderStatus, OrderStatusEnum.FINISH.getCode())
                .set(RoomOrder::getUpdateTime, LocalDateTime.now())
                .update();
        if (!changed) {
            throw new BusinessException(409, "订单状态已变更，请刷新后重试");
        }

        if (order.getRoomId() != null) {
            // 退房后房间进入待清扫，不直接置为空闲
            roomService.lambdaUpdate()
                    .eq(Room::getId, order.getRoomId())
                    .set(Room::getStatus, RoomStatusEnum.CLEANING.getCode())
                    .set(Room::getUpdateTime, LocalDateTime.now())
                    .update();
        }
    }

    // ==================== 查询 ====================

    @Override
    public Page<OrderVO> pageUserOrders(Long userId, int pageNum, int pageSize, Integer orderStatus) {
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomOrder::getUserId, userId);
        if (orderStatus != null) {
            wrapper.eq(RoomOrder::getOrderStatus, orderStatus);
        }
        wrapper.orderByDesc(RoomOrder::getCreateTime);

        Page<RoomOrder> page = new Page<>(pageNum, pageSize);
        Page<RoomOrder> result = this.page(page, wrapper);

        return convertToOrderVOPage(result);
    }

    @Override
    public Page<OrderVO> pageAllOrders(int pageNum, int pageSize, Integer orderStatus, String orderNo) {
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        if (orderStatus != null) {
            wrapper.eq(RoomOrder::getOrderStatus, orderStatus);
        }
        if (orderNo != null && !orderNo.isEmpty()) {
            wrapper.like(RoomOrder::getOrderNo, orderNo);
        }
        wrapper.orderByDesc(RoomOrder::getCreateTime);

        Page<RoomOrder> page = new Page<>(pageNum, pageSize);
        Page<RoomOrder> result = this.page(page, wrapper);

        return convertToOrderVOPage(result);
    }

    @Override
    public OrderDetailVO getOrderDetail(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException(404, "订单不存在");

        RoomType roomType = roomTypeService.getById(order.getRoomTypeId());
        com.hotel.system.entity.Hotel hotel = null;
        if (roomType != null) {
            hotel = hotelService.getById(roomType.getHotelId());
        }

        OrderDetailVO vo = new OrderDetailVO();
        fillOrderVO(vo, order);

        if (roomType != null) {
            vo.setTypeName(roomType.getTypeName());
        }
        if (hotel != null) {
            vo.setHotelName(hotel.getName());
        }
        if (order.getRoomId() != null) {
            Room room = roomService.getById(order.getRoomId());
            if (room != null) {
                vo.setRoomNum(room.getRoomNum());
            }
        }

        // 顾客入住信息
        LambdaQueryWrapper<com.hotel.system.entity.HotelCustomer> cusWrapper =
                new LambdaQueryWrapper<>();
        cusWrapper.eq(com.hotel.system.entity.HotelCustomer::getOrderNo, order.getOrderNo());
        com.hotel.system.entity.HotelCustomer customer = hotelCustomerService.getOne(cusWrapper, false);
        if (customer != null) {
            vo.setCustomerName(customer.getCustomerName());
            vo.setCustomerPhone(customer.getCustomerPhone());
            vo.setCheckInTime(customer.getCheckInTime());
        }

        // 支付信息
        Payment payment = paymentService.getByOrderNo(order.getOrderNo());
        if (payment != null) {
            vo.setPayType(payment.getPayType());
            vo.setTransactionId(payment.getTransactionId());
            if (payment.getPointsUsed() != null) {
                vo.setPointsDeduct(BigDecimal.valueOf(payment.getPointsUsed()));
            }
        }

        return vo;
    }

    // ==================== 库存维护 ====================

    /**
     * 重算某房型未来一年的日库存总量（物理房间数变化后调用，例如新增房间、房间转维修）。
     * 只调整 total，不动 booked；已有 booked 大于新 total 的行不会被改写。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void initRoomStock(Long roomTypeId) {
        int total = inventoryService.countSellableRooms(roomTypeId);
        LocalDate from = LocalDate.now();
        List<LocalDate> window = from.datesUntil(from.plusDays(INVENTORY_WINDOW_DAYS))
                .collect(Collectors.toList());
        inventoryMapper.ensureRows(roomTypeId, window, total);
        int updated = inventoryMapper.refreshTotal(roomTypeId, from, total);
        log.info("日库存已重置: roomTypeId={}, total={}, 调整行数={}", roomTypeId, total, updated);
    }

    // ==================== 超时取消 ====================

    @Override
    public void processTimeoutOrders() {
        LocalDateTime expireTime = LocalDateTime.now().minusMinutes(30);

        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomOrder::getOrderStatus, OrderStatusEnum.WAIT_PAY.getCode())
                .lt(RoomOrder::getCreateTime, expireTime);

        List<RoomOrder> list = this.list(wrapper);
        for (RoomOrder order : list) {
            try {
                doCancel(order);
                log.info("超时取消订单: orderNo={}", order.getOrderNo());
            } catch (Exception e) {
                log.error("超时取消订单失败: orderNo={}, err={}", order.getOrderNo(), e.getMessage());
            }
        }
    }

    // ==================== 内部方法 ====================

    private Room findFreeRoom(Long roomTypeId) {
        List<Room> rooms = roomService.lambdaQuery()
                .eq(Room::getRoomTypeId, roomTypeId)
                .eq(Room::getStatus, RoomStatusEnum.FREE.getCode())
                .orderByAsc(Room::getId)
                .last("limit 1")
                .list();
        return rooms.isEmpty() ? null : rooms.get(0);
    }

    /** 支付成功后尝试预分配房间；没有空闲房间就留空，等办理入住时再分。 */
    private void tryAssignRoom(Long orderId, Long roomTypeId) {
        Room room = findFreeRoom(roomTypeId);
        if (room == null) {
            log.info("支付成功但暂无空闲房间，留待入住时分配: orderId={}, roomTypeId={}", orderId, roomTypeId);
            return;
        }
        boolean locked = roomService.lambdaUpdate()
                .eq(Room::getId, room.getId())
                .eq(Room::getStatus, RoomStatusEnum.FREE.getCode())
                .set(Room::getStatus, RoomStatusEnum.OCCUPIED.getCode())
                .set(Room::getUpdateTime, LocalDateTime.now())
                .update();
        if (!locked) return;

        lambdaUpdate()
                .eq(RoomOrder::getId, orderId)
                .isNull(RoomOrder::getRoomId)
                .set(RoomOrder::getRoomId, room.getId())
                .update();
    }

    private BigDecimal getMemberDiscount(Long userId) {
        LambdaQueryWrapper<UserMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserMember::getUserId, userId);
        UserMember member = userMemberMapper.selectOne(wrapper);

        Long levelId = (member != null) ? member.getLevelId() : 1L;

        String discountKey = DISCOUNT_KEY_PREFIX + levelId;
        Object cached = redisUtil.get(discountKey);
        if (cached != null) {
            return new BigDecimal(cached.toString());
        }

        MemberLevel level = memberLevelMapper.selectById(levelId);
        BigDecimal discount = (level != null) ? level.getDiscount() : BigDecimal.ONE;
        redisUtil.setWithExpire(discountKey, discount.toString(), 3600);
        return discount;
    }

    /**
     * 订单号：{@code ORD + yyyyMMdd + 6 位序号}。
     *
     * <p>序号用 Redis INCR 生成（单线程自增，无撞号）。key 首次使用或过期后，
     * 用当天库里已有的最大序号做种子，因此 Redis 被清空也不会从 1 重新开始。
     */
    private String nextOrderNo() {
        String dateStr = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String key = ORDER_SEQ_KEY_PREFIX + dateStr;
        if (!Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
            stringRedisTemplate.opsForValue()
                    .setIfAbsent(key, String.valueOf(maxSeqInDb(dateStr)), SEQ_KEY_TTL_DAYS, TimeUnit.DAYS);
        }
        Long seq = stringRedisTemplate.opsForValue().increment(key);
        return String.format("ORD%s%06d", dateStr, seq == null ? 1L : seq);
    }

    private long maxSeqInDb(String dateStr) {
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(RoomOrder::getOrderNo)
                .likeRight(RoomOrder::getOrderNo, "ORD" + dateStr)
                .orderByDesc(RoomOrder::getOrderNo)
                .last("limit 1");
        RoomOrder last = getOne(wrapper, false);
        if (last == null || last.getOrderNo() == null) return 0L;
        String no = last.getOrderNo();
        try {
            return Long.parseLong(no.substring(no.length() - 6));
        } catch (NumberFormatException e) {
            log.warn("解析订单序号失败，按 0 处理: orderNo={}", no);
            return 0L;
        }
    }

    private Page<OrderVO> convertToOrderVOPage(Page<RoomOrder> page) {
        Page<OrderVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        if (page.getRecords().isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return voPage;
        }

        List<Long> userIds = page.getRecords().stream()
                .map(RoomOrder::getUserId).distinct().collect(Collectors.toList());
        List<Long> typeIds = page.getRecords().stream()
                .map(RoomOrder::getRoomTypeId).distinct().collect(Collectors.toList());
        // 一次性把本页涉及的房间查出来，避免逐条 getById
        List<Long> roomIds = page.getRecords().stream()
                .map(RoomOrder::getRoomId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());

        Map<Long, String> phoneMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getPhone));
        Map<Long, String> typeNameMap = roomTypeService.listByIds(typeIds).stream()
                .collect(Collectors.toMap(RoomType::getId, RoomType::getTypeName));
        Map<Long, String> roomNumMap = roomIds.isEmpty()
                ? Collections.emptyMap()
                : roomService.listByIds(roomIds).stream()
                        .collect(Collectors.toMap(Room::getId, Room::getRoomNum));

        List<OrderVO> voList = new ArrayList<>();
        for (RoomOrder o : page.getRecords()) {
            OrderVO vo = new OrderVO();
            fillOrderVO(vo, o);
            vo.setPhone(phoneMap.getOrDefault(o.getUserId(), ""));
            vo.setTypeName(typeNameMap.getOrDefault(o.getRoomTypeId(), ""));
            if (o.getRoomId() != null) {
                vo.setRoomNum(roomNumMap.getOrDefault(o.getRoomId(), ""));
            }
            voList.add(vo);
        }
        voPage.setRecords(voList);
        return voPage;
    }

    private void fillOrderVO(OrderVO vo, RoomOrder o) {
        vo.setId(o.getId());
        vo.setOrderNo(o.getOrderNo());
        vo.setUserId(o.getUserId());
        vo.setRoomTypeId(o.getRoomTypeId());
        vo.setRoomId(o.getRoomId());
        vo.setRentType(o.getRentType());
        vo.setCheckIn(o.getCheckIn());
        vo.setCheckOut(o.getCheckOut());
        vo.setDays(o.getDays());
        vo.setTotalPrice(o.getTotalPrice());
        vo.setPayPrice(o.getPayPrice());
        vo.setOrderStatus(o.getOrderStatus());
        vo.setOrderStatusDesc(OrderStatusEnum.getDescByCode(o.getOrderStatus()));
        vo.setPayStatus(o.getPayStatus());
        vo.setPayStatusDesc(PayStatusEnum.getDescByCode(o.getPayStatus()));
        vo.setPayTime(o.getPayTime());
        vo.setCancelTime(o.getCancelTime());
        vo.setCreateTime(o.getCreateTime());
    }
}
