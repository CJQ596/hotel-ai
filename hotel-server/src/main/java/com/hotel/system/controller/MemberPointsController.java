package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.common.R;
import com.hotel.system.entity.User;
import com.hotel.system.service.UserService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.hotel.system.dto.PointsExchangeDTO;
import com.hotel.system.entity.Coupon;
import com.hotel.system.entity.PointsRecord;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.CouponVO;
import com.hotel.system.vo.MemberInfoVO;
import com.hotel.system.vo.PointsRecordVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/user/member")
@Tag(name = "用户-会员积分")
public class MemberPointsController {

    @Autowired
    private MemberPointsService memberPointsService;

    @Autowired
    private UserService users;

    public record Profile(@NotBlank @Size(max = 20) String username) {}

    @PutMapping("/profile")
    public R<Void> profile(@Valid @RequestBody Profile profile) {
        users.lambdaUpdate().eq(User::getId, UserContext.getUserId())
                .set(User::getUsername, profile.username().trim()).update();
        return R.success();
    }

    @Operation(summary = "我的会员信息（等级/积分/折扣）")
    @GetMapping("/info")
    public R<MemberInfoVO> info() {
        Long userId = UserContext.getUserId();
        return R.success(memberPointsService.getMemberInfo(userId));
    }

    @Operation(summary = "积分记录分页")
    @GetMapping("/points/records")
    public R<Page<PointsRecordVO>> pointsRecords(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        Long userId = UserContext.getUserId();
        Page<PointsRecord> page = memberPointsService.pageRecords(userId, pageNum, pageSize);

        Page<PointsRecordVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        List<PointsRecordVO> voList = new ArrayList<>();
        for (PointsRecord r : page.getRecords()) {
            PointsRecordVO vo = new PointsRecordVO();
            vo.setId(r.getId());
            vo.setPoints(r.getPoints());
            vo.setType(r.getType());
            vo.setTypeDesc(getTypeDesc(r.getType()));
            vo.setRemark(r.getRemark());
            vo.setCreateTime(r.getCreateTime());
            voList.add(vo);
        }
        voPage.setRecords(voList);
        return R.success(voPage);
    }

    @Operation(summary = "积分兑换代金券/升房券")
    @PostMapping("/exchange")
    public R<String> exchange(@Valid @RequestBody PointsExchangeDTO dto) {
        Long userId = UserContext.getUserId();
        memberPointsService.exchangeCoupon(userId, dto.getPoints(), dto.getCouponType());
        return R.success("兑换成功");
    }

    @Operation(summary = "我的优惠券列表")
    @GetMapping("/coupons")
    public R<List<CouponVO>> coupons() {
        Long userId = UserContext.getUserId();
        List<Coupon> list = memberPointsService.getUserCoupons(userId);
        List<CouponVO> voList = new ArrayList<>();
        for (Coupon c : list) {
            voList.add(toCouponVO(c));
        }
        return R.success(voList);
    }

    @Operation(summary = "初始化我的会员数据")
    @PostMapping("/init")
    public R<Void> init() {
        Long userId = UserContext.getUserId();
        memberPointsService.initUserMember(userId);
        return R.success();
    }

    private String getTypeDesc(Integer type) {
        if (type == null) return "未知";
        switch (type) {
            case 1: return "下单获得";
            case 2: return "积分消耗";
            case 3: return "过期扣除";
            case 4: return "退款补偿";
            default: return "未知";
        }
    }

    private CouponVO toCouponVO(Coupon c) {
        CouponVO vo = new CouponVO();
        vo.setId(c.getId());
        vo.setCouponType(c.getCouponType());
        vo.setCouponTypeDesc(c.getCouponType() == 1 ? "代金券" : "升房券");
        vo.setAmount(c.getAmount());
        vo.setStatus(c.getStatus());
        vo.setStatusDesc(getCouponStatusDesc(c.getStatus()));
        vo.setExpireTime(c.getExpireTime());
        vo.setCreateTime(c.getCreateTime());
        return vo;
    }

    private String getCouponStatusDesc(Integer status) {
        if (status == null) return "未知";
        switch (status) {
            case 1: return "未使用";
            case 2: return "已使用";
            case 3: return "已过期";
            default: return "未知";
        }
    }
}
