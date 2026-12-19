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
import com.hotel.system.util.RedisUtil;
import com.hotel.system.vo.MemberInfoVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class MemberPointsServiceImpl implements MemberPointsService {

    private static final String DISCOUNT_KEY_PREFIX = "hotel:member:discount:";

    @Autowired
    private UserMemberMapper userMemberMapper;
    @Autowired
    private MemberLevelMapper memberLevelMapper;
    @Autowired
    private PointsRecordService pointsRecordService;
    @Autowired
    private CouponService couponService;
    @Autowired
    private RedisUtil redisUtil;

    @Override
    @Transactional
    public void earnPoints(Long userId, int points, String remark) {
        if (points > 0) change(userId, points, points, remark);
    }

    @Override
    @Transactional
    public void deductPoints(Long userId, int points, String remark) {
        if (points > 0) change(userId, -points, 0, remark);
    }

    @Override
    @Transactional
    public void reversePayment(Long userId, int used, int earned, String orderNo) {
        change(userId, used - earned, -earned, "退款退回抵扣 " + used + "，收回赠送 " + earned + "，" + orderNo);
    }

    // 余额、成长值、流水随业务事务一起提交或回滚。
    private void change(Long userId, int delta, int growth, String remark) {
        UserMember member = getOrCreateMember(userId);
        if (member.getPoints() + delta < 0 || member.getTotalPoints() + growth < 0) {
            throw new BusinessException(409, "积分不足，若已使用赠送积分请联系前台");
        }
        member.setPoints(member.getPoints() + delta);
        member.setTotalPoints(member.getTotalPoints() + growth);
        member.setUpdateTime(LocalDateTime.now());
        userMemberMapper.updateById(member);
        PointsRecord record = new PointsRecord();
        record.setUserId(userId);
        record.setPoints(delta);
        record.setType(delta < 0 ? 2 : 1);
        record.setRemark(remark);
        record.setCreateTime(LocalDateTime.now());
        pointsRecordService.save(record);
        if (growth != 0) checkAndUpgrade(userId);
    }

    @Override
    @Transactional
    public void exchangeCoupon(Long userId, int points, int couponType) {
        if (points < POINTS_PER_YUAN || (couponType != 1 && couponType != 2)) {
            throw new BusinessException(400, "请核对兑换积分及券类型");
        }
        deductPoints(userId, points, couponType == 1 ? "兑换代金券" : "兑换升房券");
        Coupon coupon = new Coupon();
        coupon.setUserId(userId);
        coupon.setCouponType(couponType);
        coupon.setAmount(BigDecimal.valueOf(points, 2));
        coupon.setStatus(1);
        coupon.setExpireTime(LocalDateTime.now().plusDays(30));
        coupon.setCreateTime(LocalDateTime.now());
        couponService.save(coupon);
    }

    // ==================== 年度过期处理 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int processAnnualExpiration(int batchSize) {
        LambdaQueryWrapper<UserMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.gt(UserMember::getPoints, 0).last("limit " + batchSize + " FOR UPDATE");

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

            totalExpired += expiredPoints;

            log.info("积分过期: userId={}, expiredPoints={}", member.getUserId(), expiredPoints);
        }

        log.info("年度积分过期处理完成: 处理{}人, 过期{}积分", list.size(), totalExpired);
        return totalExpired;
    }

    // ==================== 查询 ====================

    @Override
    public MemberInfoVO getMemberInfo(Long userId) {
        UserMember member = userMemberMapper.selectOne(new LambdaQueryWrapper<UserMember>()
                .eq(UserMember::getUserId, userId));
        if (member == null) member = getOrCreateMember(userId);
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
    @Transactional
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
        userMemberMapper.ensureMember(userId);
    }

    private UserMember getOrCreateMember(Long userId) {
        userMemberMapper.ensureMember(userId);
        return userMemberMapper.selectOne(new LambdaQueryWrapper<UserMember>()
                .eq(UserMember::getUserId, userId).last("FOR UPDATE"));
    }
}
