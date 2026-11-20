package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.dto.AssignUserRoleDTO;
import com.hotel.system.entity.Role;
import com.hotel.system.entity.User;
import com.hotel.system.entity.UserRole;
import com.hotel.system.mapper.RoleMapper;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.mapper.UserRoleMapper;
import com.hotel.system.service.UserRoleService;
import com.hotel.system.vo.UserRoleVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    @Override
    @Transactional
    public void assignRoles(AssignUserRoleDTO dto) {
        // 清理旧角色
        remove(new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, dto.getUserId()));
        // 插入新角色
        if (dto.getRoleIds() != null && !dto.getRoleIds().isEmpty()) {
            List<UserRole> list = dto.getRoleIds().stream().map(roleId -> {
                UserRole ur = new UserRole();
                ur.setUserId(dto.getUserId());
                ur.setRoleId(roleId);
                return ur;
            }).collect(Collectors.toList());
            saveBatch(list);
        }
    }

    @Override
    public UserRoleVO getUserRoles(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        UserRoleVO vo = new UserRoleVO();
        vo.setUserId(userId);
        vo.setUsername(user.getUsername());
        vo.setPhone(user.getPhone());

        List<UserRole> userRoles = list(
            new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId)
        );
        List<Long> roleIds = userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toList());
        vo.setRoleIds(roleIds);

        if (!roleIds.isEmpty()) {
            List<Role> roles = roleMapper.selectBatchIds(roleIds);
            vo.setRoleNames(roles.stream().map(Role::getRoleName).collect(Collectors.toList()));
        } else {
            vo.setRoleNames(Collections.emptyList());
        }
        return vo;
    }

    @Override
    public List<Long> getRoleIdsByUserId(Long userId) {
        List<UserRole> userRoles = list(
            new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId)
        );
        return userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toList());
    }
}
