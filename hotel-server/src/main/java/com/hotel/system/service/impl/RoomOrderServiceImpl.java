package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.dto.OrderCreateDTO;
import com.hotel.system.entity.MemberLevel;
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
import com.hotel.system.mapper.RoomOrderMapper;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.mapper.UserMemberMapper;
import com.hotel.system.service.HotelCustomerService;
import com.hotel.system.service.HotelService;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.service.PaymentService;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.RoomTypeService;
import com.hotel.system.util.LockUtil;
import com.hotel.system.util.RedisUtil;
import com.hotel.system.vo.OrderDetailVO;
import com.hotel.system.vo.OrderVO;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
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
import java.util.stream.Collectors;

@Slf4j
@Service
public class RoomOrderServiceImpl
        extends ServiceImpl<RoomOrderMapper, RoomOrder>
        implements RoomOrderService {

    private static final String STOCK_KEY_PREFIX = "hotel:room:stock:";
    private static final String DISCOUNT_KEY_PREFIX = "hotel:member:discount:";
    private static final String LOCK_KEY_PREFIX = "order:create:user:";

    private static final String LUA_DEDUCT_STOCK =
            "local key = KEYS[1] " +
            "local delta = tonumber(ARGV[1]) " +
            "local current = redis.call('get', key) " +
            "if not current then return -1 end " +
            "current = tonumber(current) " +
            "if current < delta then return 0 end " +
            "redis.call('decrby', key, delta) " +
            "return 1";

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
    private LockUtil lockUtil;
    @Autowired
    private RedisUtil redisUtil;
    @Autowired
    private MemberPointsService memberPointsService;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    // ==================== 创建订单 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createOrder(Long userId, OrderCreateDTO dto) {
        String lockKey = LOCK_KEY_PREFIX + userId;
        RLock lock = lockUtil.lock(lockKey, 10, 10, java.util.concurrent.TimeUnit.SECONDS);
        try {
            return doCreateOrder(userId, dto);
        } finally {
            lockUtil.unlock(lock);
        }
    }

    private String doCreateOrder(Long userId, OrderCreateDTO dto) {
        LocalDate checkIn = dto.getCheckIn();
        LocalDate checkOut = dto.getCheckOut();
        String rentType = dto.getRentType() != null ? dto.getRentType() : "日租";

        if (checkOut.isBefore(checkIn) || checkOut.isEqual(checkIn)) {
            throw new BusinessException("退房日期必须晚于入住日期");
        }

        long days = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (days <= 0) days = 1;

        RoomType roomType = roomTypeService.getById(dto.getRoomTypeId());
        if (roomType == null || roomType.getStatus() != 1) {
            throw new BusinessException("房型不存在或已下架");
        }

        // 1. Redis + Lua 原子扣减库存
        String stockKey = STOCK_KEY_PREFIX + roomType.getId();
        if (!redisUtil.hasKey(stockKey)) {
            initRoomStock(roomType.getId());
        }
        DefaultRedisScript<Long> script = new DefaultRedisScript<>(LUA_DEDUCT_STOCK, Long.class);
        Long result = stringRedisTemplate.execute(script, Collections.singletonList(stockKey), "1");
        if (result == null || result == -1) {
            throw new BusinessException("库存未初始化，请稍后重试");
        }
        if (result == 0) {
            throw new BusinessException("该房型已无可用房间");
        }

        // 2. 分配一个空闲房间
        Room availableRoom = findAvailableRoom(roomType.getId());
        if (availableRoom == null) {
            // 回滚库存
            stringRedisTemplate.opsForValue().increment(stockKey);
            throw new BusinessException("该房型已无可用房间");
        }

        // 3. 计算价格（会员折扣）
        BigDecimal totalPrice = roomType.getPrice().multiply(BigDecimal.valueOf(days));
        BigDecimal discount = getMemberDiscount(userId);
        BigDecimal payPrice = totalPrice.multiply(discount).setScale(2, RoundingMode.HALF_UP);

        // 4. 生成订单
        String orderNo = generateOrderNo();
        RoomOrder order = new RoomOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setRoomTypeId(roomType.getId());
        order.setRoomId(availableRoom.getId());
        order.setRentType(rentType);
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

        // 5. 创建支付流水
        paymentService.createPayment(orderNo, userId, totalPrice, payPrice, 0);

        // 6. 修改房间状态为待入住（预订中）
        availableRoom.setStatus(RoomStatusEnum.OCCUPIED.getCode());
        roomService.updateById(availableRoom);

        log.info("订单创建成功: orderNo={}, userId={}, totalPrice={}, payPrice={}",
                orderNo, userId, totalPrice, payPrice);
        return orderNo;
    }

    // ==================== 支付回调 ====================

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

        paymentService.markPaid(order.getOrderNo(), "SIM" + System.currentTimeMillis());
        memberPointsService.initUserMember(order.getUserId());
        BigDecimal paidPrice = order.getPayPrice() != null ? order.getPayPrice() : order.getTotalPrice();
        int earnedPoints = paidPrice.intValue();
        memberPointsService.earnPoints(order.getUserId(), earnedPoints,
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
        if (order == null) throw new BusinessException("订单不存在");
        doCancel(order);
    }

    @Override
    public void cancelOrder(String orderNo) {
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomOrder::getOrderNo, orderNo);
        RoomOrder order = getOne(wrapper);
        if (order == null) throw new BusinessException("订单不存在");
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

    private void doCancel(RoomOrder order) {
        Integer status = order.getOrderStatus();
        if (OrderStatusEnum.CANCEL.getCode().equals(status)
                || OrderStatusEnum.FINISH.getCode().equals(status)
                || OrderStatusEnum.REFUND.getCode().equals(status)) {
            throw new BusinessException("当前订单状态无法取消");
        }

        order.setOrderStatus(OrderStatusEnum.CANCEL.getCode());
        order.setCancelTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);

        // 释放库存
        String stockKey = STOCK_KEY_PREFIX + order.getRoomTypeId();
        stringRedisTemplate.opsForValue().increment(stockKey);

        // 释放房间
        if (order.getRoomId() != null) {
            LambdaQueryWrapper<Room> roomWrapper = new LambdaQueryWrapper<>();
            roomWrapper.eq(Room::getId, order.getRoomId());
            Room room = roomService.getOne(roomWrapper);
            if (room != null) {
                room.setStatus(RoomStatusEnum.FREE.getCode());
                roomService.updateById(room);
            }
        }
        log.info("订单已取消: orderNo={}", order.getOrderNo());
    }

    // ==================== 入住 / 退房 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkInOrder(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException("订单不存在");
        if (!OrderStatusEnum.PAID_CONFIRM.getCode().equals(order.getOrderStatus())
                && !OrderStatusEnum.CONFIRMED.getCode().equals(order.getOrderStatus())) {
            throw new BusinessException("只有已支付/已确认的订单才能办理入住");
        }
        order.setOrderStatus(OrderStatusEnum.CHECK_IN.getCode());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);

        roomService.lambdaUpdate()
                .eq(Room::getId, order.getRoomId())
                .set(Room::getStatus, RoomStatusEnum.OCCUPIED.getCode())
                .update();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishOrder(Long orderId) {
        RoomOrder order = getById(orderId);
        if (order == null) throw new BusinessException("订单不存在");
        if (!OrderStatusEnum.CHECK_IN.getCode().equals(order.getOrderStatus())) {
            throw new BusinessException("只有入住中的订单才能退房完结");
        }
        order.setOrderStatus(OrderStatusEnum.FINISH.getCode());
        order.setUpdateTime(LocalDateTime.now());
        updateById(order);

        roomService.lambdaUpdate()
                .eq(Room::getId, order.getRoomId())
                .set(Room::getStatus, RoomStatusEnum.FREE.getCode())
                .update();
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
        if (order == null) throw new BusinessException("订单不存在");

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

        // 顾客入住信息
        LambdaQueryWrapper<com.hotel.system.entity.HotelCustomer> cusWrapper =
                new LambdaQueryWrapper<>();
        cusWrapper.eq(com.hotel.system.entity.HotelCustomer::getOrderNo, order.getOrderNo());
        com.hotel.system.entity.HotelCustomer customer = hotelCustomerService.getOne(cusWrapper);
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

    // ==================== 库存管理 ====================

    @Override
    public void initRoomStock(Long roomTypeId) {
        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId).eq(Room::getStatus, 1);
        long count = roomService.count(wrapper);
        String stockKey = STOCK_KEY_PREFIX + roomTypeId;
        stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(count));
        log.info("库存初始化: roomTypeId={}, stock={}", roomTypeId, count);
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

    private Room findAvailableRoom(Long roomTypeId) {
        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Room::getRoomTypeId, roomTypeId)
                .eq(Room::getStatus, RoomStatusEnum.FREE.getCode())
                .last("limit 1");
        return roomService.getOne(wrapper);
    }

    private BigDecimal getMemberDiscount(Long userId) {
        // 从 Redis 缓存读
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

    private String generateOrderNo() {
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        LambdaQueryWrapper<RoomOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.likeRight(RoomOrder::getOrderNo, "ORD" + dateStr)
                .orderByDesc(RoomOrder::getOrderNo)
                .last("limit 1");
        RoomOrder last = getOne(wrapper);
        long seq = 1;
        if (last != null) {
            String lastNo = last.getOrderNo();
            String seqStr = lastNo.substring(lastNo.length() - 6);
            seq = Long.parseLong(seqStr) + 1;
        }
        return String.format("ORD%s%06d", dateStr, seq);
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

        Map<Long, String> phoneMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getPhone));
        Map<Long, String> typeNameMap = roomTypeService.listByIds(typeIds).stream()
                .collect(Collectors.toMap(RoomType::getId, RoomType::getTypeName));

        List<OrderVO> voList = new ArrayList<>();
        for (RoomOrder o : page.getRecords()) {
            OrderVO vo = new OrderVO();
            fillOrderVO(vo, o);
            vo.setPhone(phoneMap.getOrDefault(o.getUserId(), ""));
            vo.setTypeName(typeNameMap.getOrDefault(o.getRoomTypeId(), ""));
            Room room = roomService.getById(o.getRoomId());
            if (room != null) vo.setRoomNum(room.getRoomNum());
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
