package com.hotel.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.PageQuery;
import com.hotel.system.common.R;
import com.hotel.system.dto.AssignPermDTO;
import com.hotel.system.dto.AssignUserRoleDTO;
import com.hotel.system.dto.RoleCreateDTO;
import com.hotel.system.dto.RoleUpdateDTO;
import com.hotel.system.service.PermissionService;
import com.hotel.system.service.RoleService;
import com.hotel.system.service.UserRoleService;
import com.hotel.system.vo.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin")
@Tag(name = "管理员-角色与权限管理")
@RequiredArgsConstructor
public class AdminRoleController {

    private final RoleService roleService;
    private final UserRoleService userRoleService;
    private final PermissionService permissionService;

    // ==================== 角色 CRUD ====================

    @Operation(summary = "角色分页列表")
    @RequiresPerm("system:role:manage")
    @GetMapping("/role/page")
    public R<Page<RoleVO>> pageRoles(PageQuery pageQuery) {
        return R.success(roleService.pageRoles(pageQuery));
    }

    @Operation(summary = "角色列表（下拉用）")
    @RequiresPerm("system:role:manage")
    @GetMapping("/role/list")
    public R<List<RoleVO>> listRoles() {
        return R.success(roleService.listAll());
    }

    @Operation(summary = "新增角色")
    @LogRecord("新增角色")
    @RequiresPerm("system:role:manage")
    @PostMapping("/role/create")
    public R<RoleVO> createRole(@RequestBody RoleCreateDTO dto) {
        return R.success(roleService.createRole(dto));
    }

    @Operation(summary = "编辑角色")
    @LogRecord("编辑角色")
    @RequiresPerm("system:role:manage")
    @PutMapping("/role/update")
    public R<Void> updateRole(@RequestBody RoleUpdateDTO dto) {
        roleService.updateRole(dto);
        return R.success();
    }

    @Operation(summary = "删除角色")
    @LogRecord("删除角色")
    @RequiresPerm("system:role:manage")
    @DeleteMapping("/role/delete/{id}")
    public R<Void> deleteRole(@PathVariable Long id) {
        roleService.deleteRole(id);
        return R.success();
    }

    // ==================== 权限分配 ====================

    @Operation(summary = "为角色分配权限")
    @LogRecord("分配角色权限")
    @RequiresPerm("system:role:manage")
    @PostMapping("/role/assignPerm")
    public R<Void> assignPermissions(@RequestBody AssignPermDTO dto) {
        roleService.assignPermissions(dto);
        return R.success();
    }

    @Operation(summary = "查询角色拥有的权限")
    @RequiresPerm("system:role:manage")
    @GetMapping("/role/perms/{roleId}")
    public R<List<PermissionVO>> getRolePermissions(@PathVariable Long roleId) {
        return R.success(roleService.getRolePermissions(roleId));
    }

    @Operation(summary = "权限列表（全部）")
    @RequiresPerm("system:role:manage")
    @GetMapping("/perm/list")
    public R<List<PermissionVO>> listPermissions() {
        return R.success(permissionService.listAll());
    }

    // ==================== 用户-角色关联 ====================

    @Operation(summary = "查询用户角色")
    @RequiresPerm("system:role:manage")
    @GetMapping("/userRole/{userId}")
    public R<UserRoleVO> getUserRoles(@PathVariable Long userId) {
        return R.success(userRoleService.getUserRoles(userId));
    }

    @Operation(summary = "为用户分配角色")
    @LogRecord("分配用户角色")
    @RequiresPerm("system:role:manage")
    @PostMapping("/userRole/assign")
    public R<Void> assignUserRoles(@RequestBody AssignUserRoleDTO dto) {
        userRoleService.assignRoles(dto);
        return R.success();
    }
}
