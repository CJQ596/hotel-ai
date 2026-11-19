package com.hotel.system.vo;

import lombok.Data;

@Data
public class PermissionVO {

    private Long id;
    private String permName;
    private String permKey;
    private Long parentId;
}
