package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.common.BusinessException;
import com.hotel.system.dto.OrderCreateDTO;
import com.hotel.system.entity.MemberLevel;
import com.hotel.system.entity.Hotel;
import com.hotel.system.entity.OrderRoomHold;
import com.hotel.system.entity.Payment;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.entity.RoomType;
import com.hotel.system.entity.User;
import com.hotel.system.entity.UserMember;
import com.hotel.system.enums.OrderStatusEnum;
import com.hotel.system.enums.PayStatusEnum;
import com.hotel.system.booking.StayDates;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Value;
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
 * <p><b>物理房间</b>：下单只锁房型库存，{@code room_id} 在办理入住时
 * 才分配。{@code room.status} 只表达当下物理状态
 * （空闲/在住/清扫/维修），不表达「被预订」。
 */
@Slf4j
@Service
public class RoomOrderServiceImpl
        extends ServiceImpl<RoomOrderMapper, RoomOrder>
        implements RoomOrderService {

    private static final String DISCOUNT_KEY_PREFIX = "hotel:member:discount:";
    private static final String ORDER_SEQ_KEY_PREFIX = "hotel:order:seq:";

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
    @Autowired
    private TransactionTemplate transactions;
    @Value("${app.demo.enabled:false}")
    private boolean demoEnabled;

    // ==================== 创建订单 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createOrder(Long userId, OrderCreateDTO dto) {
        LocalDate checkIn = dto.getCheckIn();
        LocalDate checkOut = dto.getCheckOut();
        List<LocalDate> nights = new StayDates(checkIn, checkOut).nights();
        int days = nights.size();
        if (dto.getRoomTypeId() == null) throw new BusinessException("请选择房型");
        RoomType roomType = roomTypeService.lambdaQuery()
                .eq(RoomType::getId, dto.getRoomTypeId()).eq(RoomType::getStatus, 1)
                .last("FOR SHARE").one();
        if (roomType == null || !hotelService.lambdaQuery()
                .eq(Hotel::getId, roomType.getHotelId())
                .eq(Hotel::getStatus, 1).exists()) {
            throw new BusinessException(404, "房型不存在或已下架");
        }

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
        // 不锁物理房间：room_id 在办理入住时分配
        order.setRoomId(null);
        order.setRentType(roomType.getRentType());
        order.setCheckIn(checkIn);
        order.setCheckOut(checkOut);
        order.setDays(days);
        order.setTotalPrice(totalPrice);
        order.setPayPrice(payPrice);
        order.setOrderStatus(OrderStatusEnum.WAIT_PAY.getCode());
        order.setPayStatus(PayStatusEnum.UNPAID.getCode());
        order.setCreateTime(LocalDateTime.now(StayDates.ZONE));
        order.setUpdateTime(LocalDateTime.now(StayDates.ZONE));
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

        paymentService.markPaid(order.getOrderNo(), "SIM-" + order.getOrderNo());
        memberPointsService.initUserMember(order.getUserId());
        BigDecimal paidPrice = order.getPayPrice() != null ? order.getPayPrice() : order.getTotalPrice();
        memberPointsService.earnPoints(order.getUserId(), paidPrice.intValue(),
                "订单支付赠送积分 " + order.getOrderNo());
        log.info("订单支付成功: orderNo={}", order.getOrderNo());
    }

    private boolean markPaid(Long orderId, Long userId, BigDecimal payPrice) {
        if (!demoEnabled) throw new BusinessException(403, "模拟支付未启用");
        LambdaUpdateWrapper<RoomOrder> uw = new LambdaUpdateWrapper<>();
        uw.eq(RoomOrder::getId, orderId)
                .eq(RoomOrder::getOrderStatus, OrderStatusEnum.WAIT_PAY.getCode())
                .gt(RoomOrder::getCreateTime, LocalDateTime.now(StayDates.ZONE).minusMinutes(30))
                .set(RoomOrder::getOrderStatus, OrderStatusEnum.PAID_CONFIRM.getCode())
                .set(RoomOrder::getPayStatus, PayStatusEnum.PAID.getCode())
                .set(RoomOrder::getPayTime, LocalDateTime.now(StayDates.ZONE))
                .set(RoomOrder::getUpdateTime, LocalDateTime.now(StayDates.ZONE));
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
        BigDecimal maxDiscount = order.getPayPrice() == null ? order.getTotalPrice() : order.getPayPrice();
        if (pointsDiscount.compareTo(maxDiscount) > 0) {
            pointsDiscount = maxDiscount;
            usePoints = maxDiscount.multiply(BigDecimal.valueOf(MemberPointsService.POINTS_PER_YUAN)).intValue();
        }
        BigDecimal payPrice = maxDiscount.subtract(pointsDiscount);

        if (!markPaid(orderId, userId, payPrice)) {
            throw new BusinessException(409, "订单不可支付");
        }

        memberPointsService.deductPoints(order.getUserId(), usePoints, "支付抵扣 " + order.getOrderNo());
        Payment payment = paymentService.getByOrderNo(order.getOrderNo());
        if (payment == null) throw new BusinessException(409, "未找到支付记录");
        payment.setPayAmount(payPrice);
        payment.setPointsUsed(usePoints);
        paymentService.updateById(payment);
        paymentService.markPaid(order.getOrderNo(), "SIM-" + order.getOrderNo());
        memberPointsService.earnPoints(order.getUserId(), payPrice.intValue(), "订单支付赠送积分 " + order.getOrderNo());
        log.info("订单支付成功(含积分抵扣): orderNo={}, usePoints={}, payPrice={}",
                order.getOrderNo(), usePoints, payPrice);
    }

    // ==================== 取消订单 ====================

    @Override
    @Transactional
    public void cancelOrder(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException(404, "订单不存在");
        doCancel(order);
    }

    @Override
    @Transactional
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
        if (!OrderStatusEnum.WAIT_PAY.getCode().equals(statusBefore)) {
            throw new BusinessException(409, "仅待支付订单可取消");
        }

        boolean changed = lambdaUpdate()
                .eq(RoomOrder::getId, order.getId())
                .eq(RoomOrder::getOrderStatus, statusBefore)
                .set(RoomOrder::getOrderStatus, OrderStatusEnum.CANCEL.getCode())
                .set(RoomOrder::getCancelTime, LocalDateTime.now(StayDates.ZONE))
                .set(RoomOrder::getUpdateTime, LocalDateTime.now(StayDates.ZONE))
                .update();
        if (!changed) {
            throw new BusinessException(409, "订单状态已变更，请刷新后重试");
        }

        releaseNights(order);
    }

    @Override
    @Transactional
    public void refundOrder(Long orderId, Long userId) {
        if (!demoEnabled) throw new BusinessException(403, "模拟退款未启用");
        RoomOrder order = requireOwnedOrder(orderId, userId);
        boolean changed = lambdaUpdate().eq(RoomOrder::getId, orderId)
                .eq(RoomOrder::getUserId, userId)
                .in(RoomOrder::getOrderStatus, OrderStatusEnum.PAID_CONFIRM.getCode(), OrderStatusEnum.CONFIRMED.getCode())
                .eq(RoomOrder::getPayStatus, PayStatusEnum.PAID.getCode())
                .set(RoomOrder::getOrderStatus, OrderStatusEnum.REFUND.getCode())
                .set(RoomOrder::getPayStatus, PayStatusEnum.REFUNDED.getCode())
                .set(RoomOrder::getUpdateTime, LocalDateTime.now(StayDates.ZONE)).update();
        if (!changed) throw new BusinessException(409, "仅待入住的已支付订单可退款");
        Payment payment = paymentService.getByOrderNo(order.getOrderNo());
        if (payment == null || !"SIMULATION".equals(payment.getPayType())
                || !PayStatusEnum.PAID.getCode().equals(payment.getStatus())) {
            throw new BusinessException(409, "请联系前台核实支付记录");
        }
        releaseNights(order);
        memberPointsService.reversePayment(userId, payment.getPointsUsed(), payment.getPayAmount().intValue(), order.getOrderNo());
        paymentService.markRefunded(order.getOrderNo());
    }

    private void releaseNights(RoomOrder order) {
        List<OrderRoomHold> holds = holdMapper.selectByOrderNo(order.getOrderNo());
        if (holds.size() != order.getDays()) {
            throw new BusinessException(409, "间夜占用记录不完整，请联系前台核查");
        }
        for (int i = 0; i < holds.size(); i++) {
            OrderRoomHold hold = holds.get(i);
            if (!order.getRoomTypeId().equals(hold.getRoomTypeId())
                    || !order.getCheckIn().plusDays(i).equals(hold.getBizDate())
                    || inventoryMapper.release(hold.getRoomTypeId(), hold.getBizDate()) != 1) {
                throw new BusinessException(409, "间夜库存异常，请联系前台核查");
            }
        }
        if (holdMapper.deleteByOrderNo(order.getOrderNo()) != holds.size()) {
            throw new BusinessException(409, "占用明细发生变化，取消失败");
        }
    }

    // ==================== 查询 ====================

    @Override
    public Page<OrderVO> pageUserOrders(Long userId, int pageNum, int pageSize, Integer orderStatus) {
        if (pageNum < 1 || pageSize < 1 || pageSize > 100) throw new BusinessException("分页参数无效");
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomOrder::getUserId, userId);
        if (orderStatus != null) {
            wrapper.eq(RoomOrder::getOrderStatus, orderStatus);
        }
        wrapper.orderByDesc(RoomOrder::getCreateTime, RoomOrder::getId);

        Page<RoomOrder> page = new Page<>(pageNum, pageSize);
        Page<RoomOrder> result = this.page(page, wrapper);

        return convertToOrderVOPage(result);
    }

    @Override
    public Page<OrderVO> pageAllOrders(Page<RoomOrder> page, LambdaQueryWrapper<RoomOrder> filters) {
        return convertToOrderVOPage(this.page(page, filters));
    }

    @Override
    public OrderDetailVO getOrderDetail(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException(404, "订单不存在");

        RoomType roomType = roomTypeService.getById(order.getRoomTypeId());
        Hotel hotel = null;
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
        cusWrapper.eq(com.hotel.system.entity.HotelCustomer::getOrderNo, order.getOrderNo())
                .orderByAsc(com.hotel.system.entity.HotelCustomer::getId).last("LIMIT 1");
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

    // ==================== 超时取消 ====================

    @Override
    public void processTimeoutOrders() {
        LocalDateTime expireTime = LocalDateTime.now(StayDates.ZONE).minusMinutes(30);

        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomOrder::getOrderStatus, OrderStatusEnum.WAIT_PAY.getCode())
                .le(RoomOrder::getCreateTime, expireTime);

        List<RoomOrder> list = this.list(wrapper);
        for (RoomOrder order : list) {
            try {
                transactions.executeWithoutResult(tx -> doCancel(order));
                log.info("超时取消订单: orderNo={}", order.getOrderNo());
            } catch (Exception e) {
                log.error("超时取消订单失败: orderNo={}, err={}", order.getOrderNo(), e.getMessage());
            }
        }
    }

    // ==================== 内部方法 ====================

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
        String dateStr = LocalDate.now(StayDates.ZONE).format(DateTimeFormatter.BASIC_ISO_DATE);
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
        Map<Long, RoomType> types = roomTypeService.listByIds(typeIds).stream()
                .collect(Collectors.toMap(RoomType::getId, type -> type));
        List<Long> hotelIds = types.values().stream().map(RoomType::getHotelId).distinct().toList();
        Map<Long, String> hotels = hotelIds.isEmpty() ? Map.of() : hotelService.listByIds(hotelIds).stream()
                .collect(Collectors.toMap(Hotel::getId, Hotel::getName));
        Map<Long, String> roomNumMap = roomIds.isEmpty()
                ? Collections.emptyMap()
                : roomService.listByIds(roomIds).stream()
                        .collect(Collectors.toMap(Room::getId, Room::getRoomNum));

        List<OrderVO> voList = new ArrayList<>();
        for (RoomOrder o : page.getRecords()) {
            OrderVO vo = new OrderVO();
            fillOrderVO(vo, o);
            vo.setPhone(phoneMap.getOrDefault(o.getUserId(), ""));
            RoomType type = types.get(o.getRoomTypeId());
            if (type != null) {
                vo.setTypeName(type.getTypeName());
                vo.setHotelName(hotels.get(type.getHotelId()));
            }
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
        vo.setUpdateTime(o.getUpdateTime());
    }
}
