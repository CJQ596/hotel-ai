package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.UserMember;

public interface UserMemberMapper extends BaseMapper<UserMember> {
    @org.apache.ibatis.annotations.Insert("""
        INSERT INTO user_member(user_id, level_id, points, total_points, update_time)
        VALUES (#{userId}, 1, 0, 0, NOW()) ON DUPLICATE KEY UPDATE user_id = user_id
        """)
    void ensureMember(Long userId);
}
