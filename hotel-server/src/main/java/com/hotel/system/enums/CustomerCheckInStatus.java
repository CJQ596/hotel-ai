package com.hotel.system.enums;

import lombok.Getter;

@Getter
public enum CustomerCheckInStatus {

    CHECK_IN(1, "在住"),
    CHECK_OUT(2, "已退房");

    private final Integer code;
    private final String desc;

    @SuppressWarnings("unused")
    CustomerCheckInStatus(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
