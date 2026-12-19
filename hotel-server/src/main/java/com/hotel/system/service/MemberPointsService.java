package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.entity.Coupon;
import com.hotel.system.entity.PointsRecord;
import com.hotel.system.vo.MemberInfoVO;

import java.util.List;

public interface MemberPointsService {

    /** 100积分=1元 */
    int POINTS_PER_YUAN = 100;

    /** 支付成功赠送积分（1元=1分） */
    void earnPoints(Long userId, int points, String remark);

    /** 积分抵扣（会员行锁，与支付同事务） */
    void deductPoints(Long userId, int points, String remark);

    /** 积分补偿（退款/支付失败回退） */
    void reversePayment(Long userId, int used, int earned, String orderNo);

    /** 积分兑换代金券 */
    void exchangeCoupon(Long userId, int points, int couponType);

    /** 年度积分过期处理（分批处理） */
    int processAnnualExpiration(int batchSize);

    /** 会员信息 */
    MemberInfoVO getMemberInfo(Long userId);

    /** 积分记录分页 */
    Page<PointsRecord> pageRecords(Long userId, int pageNum, int pageSize);

    /** 我的优惠券 */
    List<Coupon> getUserCoupons(Long userId);

    /** 刷新会员折扣缓存 */
    void refreshDiscountCache(Long levelId);

    /** 自动检查升级 */
    void checkAndUpgrade(Long userId);

    /** 初始化用户会员记录 */
    void initUserMember(Long userId);
}
