package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.dto.AssignUserRoleDTO;
import com.hotel.system.entity.UserRole;
import com.hotel.system.vo.UserRoleVO;

import java.util.List;

public interface UserRoleService extends IService<UserRole> {

    void assignRoles(AssignUserRoleDTO dto);

    UserRoleVO getUserRoles(Long userId);

    List<Long> getRoleIdsByUserId(Long userId);
}
