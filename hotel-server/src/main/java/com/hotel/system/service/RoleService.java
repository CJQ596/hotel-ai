package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.common.PageQuery;
import com.hotel.system.dto.AssignPermDTO;
import com.hotel.system.dto.RoleCreateDTO;
import com.hotel.system.dto.RoleUpdateDTO;
import com.hotel.system.entity.Role;
import com.hotel.system.vo.PermissionVO;
import com.hotel.system.vo.RoleVO;

import java.util.List;
import java.util.Set;

public interface RoleService extends IService<Role> {

    Page<RoleVO> pageRoles(PageQuery pageQuery);

    List<RoleVO> listAll();

    RoleVO createRole(RoleCreateDTO dto);

    void updateRole(RoleUpdateDTO dto);

    void deleteRole(Long id);

    void assignPermissions(AssignPermDTO dto);

    List<PermissionVO> getRolePermissions(Long roleId);

    /** 获取角色拥有的权限key集合（用于权限校验，带Redis缓存） */
    Set<String> getRolePermKeys(Long roleId);

    /** 获取用户所有角色的权限key并集 */
    Set<String> getUserPermKeys(Long userId);
}
