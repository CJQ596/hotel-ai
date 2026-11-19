package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.entity.Permission;
import com.hotel.system.vo.PermissionVO;

import java.util.List;

public interface PermissionService extends IService<Permission> {

    List<PermissionVO> listAll();
}
