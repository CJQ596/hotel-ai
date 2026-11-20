package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.User;
import com.hotel.system.entity.UserIdentity;
import com.hotel.system.enums.IdentityVerifyStatus;
import com.hotel.system.mapper.UserIdentityMapper;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.service.UserIdentityService;
import com.hotel.system.util.AesUtil;
import com.hotel.system.vo.AdminIdentityVO;
import com.hotel.system.vo.UserIdentityVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class UserIdentityServiceImpl
        extends ServiceImpl<UserIdentityMapper, UserIdentity>
        implements UserIdentityService {

    @Autowired
    private AesUtil aesUtil;

    @Autowired
    private UserMapper userMapper;

    @Override
    public void submitIdentity(Long userId, String realName, String idCardType, String idCardNo) {
        LambdaQueryWrapper<UserIdentity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserIdentity::getUserId, userId);
        UserIdentity existing = this.getOne(wrapper);

        if (existing != null
                && IdentityVerifyStatus.VERIFIED.getCode().equals(existing.getVerifyStatus())) {
            throw new BusinessException("您已完成实名认证，无需重复提交");
        }

        String encryptedIdCard;
        try {
            encryptedIdCard = aesUtil.encrypt(idCardNo);
        } catch (Exception e) {
            throw new BusinessException("证件信息加密失败，请稍后重试");
        }

        UserIdentity identity = (existing != null) ? existing : new UserIdentity();
        identity.setUserId(userId);
        identity.setRealName(realName);
        identity.setIdCardType(idCardType);
        identity.setIdCardNo(encryptedIdCard);
        identity.setVerifyStatus(IdentityVerifyStatus.REVIEWING.getCode());
        identity.setUpdateTime(LocalDateTime.now());
        if (existing == null) {
            identity.setCreateTime(LocalDateTime.now());
        }

        try {
            this.saveOrUpdate(identity);
        } catch (DuplicateKeyException e) {
            if (e.getMessage().contains("uk_user_id")) {
                throw new BusinessException("您已提交过实名信息，请勿重复操作");
            }
            if (e.getMessage().contains("uk_id_card_no")) {
                throw new BusinessException("该证件号已被其他用户绑定");
            }
            throw new BusinessException("实名信息提交失败，可能存在重复记录");
        }
    }

    @Override
    public UserIdentityVO getIdentityInfo(Long userId) {
        LambdaQueryWrapper<UserIdentity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserIdentity::getUserId, userId);
        UserIdentity identity = this.getOne(wrapper);

        if (identity == null) {
            return null;
        }

        UserIdentityVO vo = new UserIdentityVO();
        vo.setRealName(maskRealName(identity.getRealName()));
        vo.setIdCardTypeDesc("ID_CARD".equals(identity.getIdCardType()) ? "身份证" : "护照");

        String plainIdCard;
        try {
            plainIdCard = aesUtil.decrypt(identity.getIdCardNo());
        } catch (Exception e) {
            plainIdCard = identity.getIdCardNo();
        }
        vo.setIdCardNoMask(maskIdCard(plainIdCard));
        vo.setVerifyStatus(identity.getVerifyStatus());
        vo.setVerifyStatusDesc(IdentityVerifyStatus.getDescByCode(identity.getVerifyStatus()));
        vo.setVerifyTime(identity.getVerifyTime());
        return vo;
    }

    @Override
    public void assertVerified(Long userId) {
        LambdaQueryWrapper<UserIdentity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserIdentity::getUserId, userId);
        UserIdentity identity = this.getOne(wrapper);

        if (identity == null
                || !IdentityVerifyStatus.VERIFIED.getCode().equals(identity.getVerifyStatus())) {
            throw new BusinessException("预订高星级房型需要先完成实名认证");
        }
    }

    @Override
    public Page<AdminIdentityVO> pageIdentityList(int pageNum, int pageSize, Integer verifyStatus) {
        LambdaQueryWrapper<UserIdentity> wrapper = new LambdaQueryWrapper<>();
        if (verifyStatus != null) {
            wrapper.eq(UserIdentity::getVerifyStatus, verifyStatus);
        }
        wrapper.orderByDesc(UserIdentity::getCreateTime);

        Page<UserIdentity> page = new Page<>(pageNum, pageSize);
        Page<UserIdentity> result = this.page(page, wrapper);

        List<Long> userIds = result.getRecords().stream()
                .map(UserIdentity::getUserId)
                .distinct()
                .collect(Collectors.toList());

        Map<Long, String> phoneMap = Map.of();
        if (!userIds.isEmpty()) {
            List<User> users = userMapper.selectBatchIds(userIds);
            phoneMap = users.stream()
                    .collect(Collectors.toMap(User::getId, User::getPhone));
        }

        List<AdminIdentityVO> voList = new ArrayList<>();
        for (UserIdentity identity : result.getRecords()) {
            AdminIdentityVO vo = new AdminIdentityVO();
            vo.setId(identity.getId());
            vo.setUserId(identity.getUserId());
            vo.setPhone(phoneMap.getOrDefault(identity.getUserId(), ""));
            vo.setRealName(identity.getRealName());
            vo.setIdCardType(identity.getIdCardType());
            try {
                vo.setIdCardNo(aesUtil.decrypt(identity.getIdCardNo()));
            } catch (Exception e) {
                vo.setIdCardNo(identity.getIdCardNo());
            }
            vo.setVerifyStatus(identity.getVerifyStatus());
            vo.setVerifyStatusDesc(IdentityVerifyStatus.getDescByCode(identity.getVerifyStatus()));
            vo.setVerifyTime(identity.getVerifyTime());
            vo.setCreateTime(identity.getCreateTime());
            voList.add(vo);
        }

        Page<AdminIdentityVO> voPage = new Page<>(pageNum, pageSize, result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public void approveIdentity(Long id) {
        UserIdentity identity = this.getById(id);
        if (identity == null) {
            throw new BusinessException("认证记录不存在");
        }
        if (!IdentityVerifyStatus.REVIEWING.getCode().equals(identity.getVerifyStatus())) {
            throw new BusinessException("只能审核状态为'审核中'的记录");
        }
        identity.setVerifyStatus(IdentityVerifyStatus.VERIFIED.getCode());
        identity.setVerifyTime(LocalDateTime.now());
        identity.setUpdateTime(LocalDateTime.now());
        this.updateById(identity);
    }

    @Override
    public void rejectIdentity(Long id) {
        UserIdentity identity = this.getById(id);
        if (identity == null) {
            throw new BusinessException("认证记录不存在");
        }
        if (!IdentityVerifyStatus.REVIEWING.getCode().equals(identity.getVerifyStatus())) {
            throw new BusinessException("只能审核状态为'审核中'的记录");
        }
        identity.setVerifyStatus(IdentityVerifyStatus.UNVERIFIED.getCode());
        identity.setUpdateTime(LocalDateTime.now());
        this.updateById(identity);
    }

    // ========== 脱敏工具方法 ==========

    private String maskRealName(String realName) {
        if (realName == null || realName.isEmpty()) {
            return "*";
        }
        if (realName.length() == 1) {
            return "*";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(realName.charAt(0));
        for (int i = 1; i < realName.length(); i++) {
            sb.append('*');
        }
        return sb.toString();
    }

    private String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 8) {
            return "****";
        }
        return idCard.substring(0, 3) + "**** **** **** " + idCard.substring(idCard.length() - 4);
    }
}
