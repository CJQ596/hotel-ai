package com.hotel.system.vo;

import lombok.Data;

import java.util.List;

@Data
public class RoleVO {

    private Long id;
    private String roleName;
    private String remark;
    private List<Long> permIds;
    private List<String> permNames;
}
