package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.entity.UserIdentity;
import com.hotel.system.vo.AdminIdentityVO;
import com.hotel.system.vo.UserIdentityVO;

public interface UserIdentityService extends IService<UserIdentity> {

    void submitIdentity(Long userId, String realName, String idCardType, String idCardNo);

    UserIdentityVO getIdentityInfo(Long userId);

    void assertVerified(Long userId);

    Page<AdminIdentityVO> pageIdentityList(int pageNum, int pageSize, Integer verifyStatus);

    void approveIdentity(Long id);

    void rejectIdentity(Long id);
}
