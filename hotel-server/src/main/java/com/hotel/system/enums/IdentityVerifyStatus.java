package com.hotel.system.enums;

import lombok.Getter;

@Getter
public enum IdentityVerifyStatus {

    UNVERIFIED(1, "未认证"),
    VERIFIED(2, "已认证"),
    REVIEWING(3, "审核中");

    private final Integer code;
    private final String desc;

    IdentityVerifyStatus(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static String getDescByCode(Integer code) {
        for (IdentityVerifyStatus status : values()) {
            if (status.code.equals(code)) {
                return status.desc;
            }
        }
        return "未知";
    }
}
