package com.hotel.system.vo;

import lombok.Data;

import java.util.List;

@Data
public class UserRoleVO {

    private Long userId;
    private String username;
    private String phone;
    private List<Long> roleIds;
    private List<String> roleNames;
}
