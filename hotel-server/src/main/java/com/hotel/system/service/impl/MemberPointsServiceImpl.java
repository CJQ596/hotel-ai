package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.entity.Coupon;
import com.hotel.system.entity.MemberLevel;
import com.hotel.system.entity.PointsRecord;
import com.hotel.system.entity.UserMember;
import com.hotel.system.mapper.MemberLevelMapper;
import com.hotel.system.mapper.UserMemberMapper;
import com.hotel.system.service.CouponService;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.service.PointsRecordService;
import com.hotel.system.util.LockUtil;
import com.hotel.system.util.RedisUtil;
import com.hotel.system.vo.MemberInfoVO;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
public class MemberPointsServiceImpl implements MemberPointsService {

    private static final String POINTS_KEY_PREFIX = "user:points:";
    private static final String DISCOUNT_KEY_PREFIX = "hotel:member:discount:";
    private static final String LOCK_KEY_PREFIX = "member:points:";

    private static final String LUA_DEDUCT_POINTS =
            "local key = KEYS[1] " +
            "local points = tonumber(ARGV[1]) " +
            "local current = redis.call('get', key) " +
            "if not current then return -1 end " +
            "current = tonumber(current) " +
            "if current < points then return 0 end " +
            "redis.call('decrby', key, points) " +
            "return 1";

    @Autowired
    private UserMemberMapper userMemberMapper;
    @Autowired
    private MemberLevelMapper memberLevelMapper;
    @Autowired
    private PointsRecordService pointsRecordService;
    @Autowired
    private CouponService couponService;
    @Autowired
    private LockUtil lockUtil;
    @Autowired
    private RedisUtil redisUtil;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    // ==================== 获取积分 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void earnPoints(Long userId, int points, String remark) {
        if (points <= 0) return;

        String lockKey = LOCK_KEY_PREFIX + "earn:" + userId;
        RLock lock = lockUtil.lock(lockKey, 10, 10, java.util.concurrent.TimeUnit.SECONDS);
        try {
            UserMember member = getOrCreateMember(userId);
            member.setPoints(member.getPoints() + points);
            member.setTotalPoints(member.getTotalPoints() + points);
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.updateById(member);

            PointsRecord record = new PointsRecord();
            record.setUserId(userId);
            record.setPoints(points);
            record.setType(1);
            record.setRemark(remark);
            record.setCreateTime(LocalDateTime.now());
            pointsRecordService.save(record);

            syncPointsToRedis(userId, member.getPoints());

            log.info("积分获取: userId={}, points={}, remark={}", userId, points, remark);
        } finally {
            lockUtil.unlock(lock);
        }

        checkAndUpgrade(userId);
    }

    // ==================== 积分抵扣 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deductPoints(Long userId, int points, String remark) {
        if (points <= 0) return;

        String pointsKey = POINTS_KEY_PREFIX + userId;
        if (!redisUtil.hasKey(pointsKey)) {
            initPointsToRedis(userId);
        }

        DefaultRedisScript<Long> script = new DefaultRedisScript<>(LUA_DEDUCT_POINTS, Long.class);
        Long result = stringRedisTemplate.execute(script, Collections.singletonList(pointsKey), String.valueOf(points));

        if (result == null || result == -1) {
            throw new BusinessException("积分未初始化，请稍后重试");
        }
        if (result == 0) {
            throw new BusinessException("可用积分不足");
        }

        try {
            UserMember member = getOrCreateMember(userId);
            member.setPoints(member.getPoints() - points);
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.updateById(member);

            PointsRecord record = new PointsRecord();
            record.setUserId(userId);
            record.setPoints(-points);
            record.setType(2);
            record.setRemark(remark);
            record.setCreateTime(LocalDateTime.now());
            pointsRecordService.save(record);

            log.info("积分抵扣: userId={}, points={}, remark={}", userId, points, remark);
        } catch (Exception e) {
            stringRedisTemplate.opsForValue().increment(pointsKey, points);
            log.error("积分抵扣DB写入失败，已回补Redis: userId={}, points={}", userId, points, e);
            throw new BusinessException("积分抵扣失败，已退还积分");
        }
    }

    // ==================== 积分补偿 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refundPoints(Long userId, int points, String remark) {
        if (points <= 0) return;

        String lockKey = LOCK_KEY_PREFIX + "refund:" + userId;
        RLock lock = lockUtil.lock(lockKey, 10, 10, java.util.concurrent.TimeUnit.SECONDS);
        try {
            UserMember member = getOrCreateMember(userId);
            member.setPoints(member.getPoints() + points);
            if (remark != null && remark.contains("退款")) {
                member.setTotalPoints(member.getTotalPoints() - points);
            }
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.updateById(member);

            PointsRecord record = new PointsRecord();
            record.setUserId(userId);
            record.setPoints(points);
            record.setType(4);
            record.setRemark(remark);
            record.setCreateTime(LocalDateTime.now());
            pointsRecordService.save(record);

            syncPointsToRedis(userId, member.getPoints());

            log.info("积分补偿: userId={}, points={}, remark={}", userId, points, remark);
        } finally {
            lockUtil.unlock(lock);
        }
    }

    // ==================== 积分兑换代金券 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void exchangeCoupon(Long userId, int points, int couponType) {
        if (points < POINTS_PER_YUAN) {
            throw new BusinessException("至少需要" + POINTS_PER_YUAN + "积分才能兑换");
        }

        String lockKey = LOCK_KEY_PREFIX + "exchange:" + userId;
        RLock lock = lockUtil.lock(lockKey, 10, 10, java.util.concurrent.TimeUnit.SECONDS);
        try {
            UserMember member = getOrCreateMember(userId);
            if (member.getPoints() < points) {
                throw new BusinessException("可用积分不足");
            }

            member.setPoints(member.getPoints() - points);
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.updateById(member);

            PointsRecord record = new PointsRecord();
            record.setUserId(userId);
            record.setPoints(-points);
            record.setType(2);
            record.setRemark("兑换" + (couponType == 1 ? "代金券" : "升房券"));
            record.setCreateTime(LocalDateTime.now());
            pointsRecordService.save(record);

            BigDecimal couponAmount = BigDecimal.valueOf(points)
                    .divide(BigDecimal.valueOf(POINTS_PER_YUAN), 2, java.math.RoundingMode.DOWN);

            Coupon coupon = new Coupon();
            coupon.setUserId(userId);
            coupon.setCouponType(couponType);
            coupon.setAmount(couponAmount);
            coupon.setStatus(1);
            coupon.setExpireTime(LocalDateTime.now().plusDays(30));
            coupon.setCreateTime(LocalDateTime.now());
            couponService.save(coupon);

            syncPointsToRedis(userId, member.getPoints());

            log.info("积分兑换: userId={}, points={}, couponType={}, amount={}", userId, points, couponType, couponAmount);
        } finally {
            lockUtil.unlock(lock);
        }
    }

    // ==================== 年度过期处理 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int processAnnualExpiration(int batchSize) {
        LambdaQueryWrapper<UserMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.gt(UserMember::getPoints, 0).last("limit " + batchSize);

        List<UserMember> list = userMemberMapper.selectList(wrapper);
        int totalExpired = 0;

        for (UserMember member : list) {
            int expiredPoints = member.getPoints();
            if (expiredPoints <= 0) continue;

            member.setPoints(0);
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.updateById(member);

            PointsRecord record = new PointsRecord();
            record.setUserId(member.getUserId());
            record.setPoints(-expiredPoints);
            record.setType(3);
            record.setRemark("年度积分过期清理");
            record.setCreateTime(LocalDateTime.now());
            pointsRecordService.save(record);

            syncPointsToRedis(member.getUserId(), 0);
            totalExpired += expiredPoints;

            log.info("积分过期: userId={}, expiredPoints={}", member.getUserId(), expiredPoints);
        }

        log.info("年度积分过期处理完成: 处理{}人, 过期{}积分", list.size(), totalExpired);
        return totalExpired;
    }

    // ==================== 查询 ====================

    @Override
    public MemberInfoVO getMemberInfo(Long userId) {
        UserMember member = getOrCreateMember(userId);
        MemberLevel level = memberLevelMapper.selectById(member.getLevelId());

        MemberInfoVO vo = new MemberInfoVO();
        vo.setUserId(userId);
        vo.setLevelId(member.getLevelId());
        vo.setLevelName(level != null ? level.getLevelName() : "普通会员");
        vo.setPoints(member.getPoints());
        vo.setTotalPoints(member.getTotalPoints());
        vo.setDiscount(level != null ? level.getDiscount() : BigDecimal.ONE);

        LambdaQueryWrapper<MemberLevel> nextWrapper = new LambdaQueryWrapper<>();
        nextWrapper.gt(MemberLevel::getNeedPoints, member.getTotalPoints())
                .orderByAsc(MemberLevel::getNeedPoints)
                .last("limit 1");
        MemberLevel nextLevel = memberLevelMapper.selectOne(nextWrapper);
        if (nextLevel != null) {
            vo.setNextLevelPoints(nextLevel.getNeedPoints());
            vo.setNextLevelName(nextLevel.getLevelName());
        }

        return vo;
    }

    @Override
    public Page<PointsRecord> pageRecords(Long userId, int pageNum, int pageSize) {
        LambdaQueryWrapper<PointsRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PointsRecord::getUserId, userId)
                .orderByDesc(PointsRecord::getCreateTime);
        Page<PointsRecord> page = new Page<>(pageNum, pageSize);
        return pointsRecordService.page(page, wrapper);
    }

    @Override
    public List<Coupon> getUserCoupons(Long userId) {
        LambdaQueryWrapper<Coupon> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Coupon::getUserId, userId)
                .orderByDesc(Coupon::getCreateTime);
        return couponService.list(wrapper);
    }

    // ==================== 折扣缓存 ====================

    @Override
    public void refreshDiscountCache(Long levelId) {
        MemberLevel level = memberLevelMapper.selectById(levelId);
        if (level != null) {
            String discountKey = DISCOUNT_KEY_PREFIX + levelId;
            redisUtil.setWithExpire(discountKey, level.getDiscount().toString(), 3600);
            log.info("刷新折扣缓存: levelId={}, discount={}", levelId, level.getDiscount());
        }
    }

    // ==================== 升级检查 ====================

    @Override
    public void checkAndUpgrade(Long userId) {
        UserMember member = getOrCreateMember(userId);

        LambdaQueryWrapper<MemberLevel> wrapper = new LambdaQueryWrapper<>();
        wrapper.le(MemberLevel::getNeedPoints, member.getTotalPoints())
                .orderByDesc(MemberLevel::getNeedPoints)
                .last("limit 1");
        MemberLevel newLevel = memberLevelMapper.selectOne(wrapper);

        if (newLevel != null && !newLevel.getId().equals(member.getLevelId())) {
            Long oldLevelId = member.getLevelId();
            member.setLevelId(newLevel.getId());
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.updateById(member);

            refreshDiscountCache(oldLevelId);
            refreshDiscountCache(newLevel.getId());

            log.info("会员升级: userId={}, oldLevel={}, newLevel={}", userId, oldLevelId, newLevel.getId());
        }
    }

    // ==================== 初始化 ====================

    @Override
    public void initUserMember(Long userId) {
        LambdaQueryWrapper<UserMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserMember::getUserId, userId);
        if (userMemberMapper.selectOne(wrapper) == null) {
            UserMember member = new UserMember();
            member.setUserId(userId);
            member.setLevelId(1L);
            member.setPoints(0);
            member.setTotalPoints(0);
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.insert(member);
        }
        initPointsToRedis(userId);
    }

    // ==================== 内部方法 ====================

    private UserMember getOrCreateMember(Long userId) {
        LambdaQueryWrapper<UserMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserMember::getUserId, userId);
        UserMember member = userMemberMapper.selectOne(wrapper);
        if (member == null) {
            member = new UserMember();
            member.setUserId(userId);
            member.setLevelId(1L);
            member.setPoints(0);
            member.setTotalPoints(0);
            member.setUpdateTime(LocalDateTime.now());
            userMemberMapper.insert(member);
        }
        return member;
    }

    private void initPointsToRedis(Long userId) {
        String key = POINTS_KEY_PREFIX + userId;
        if (!redisUtil.hasKey(key)) {
            UserMember member = getOrCreateMember(userId);
            stringRedisTemplate.opsForValue().set(key, String.valueOf(member.getPoints()));
        }
    }

    private void syncPointsToRedis(Long userId, int points) {
        stringRedisTemplate.opsForValue().set(POINTS_KEY_PREFIX + userId, String.valueOf(points));
    }
}
