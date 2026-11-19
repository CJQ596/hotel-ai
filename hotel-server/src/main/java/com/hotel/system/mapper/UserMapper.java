package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.User;
import org.apache.ibatis.annotations.Mapper;

/**
 * UserMApper
 * BaseMapper 提供了单表CRUD
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
