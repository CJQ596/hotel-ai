package com.hotel.system.enums;

import lombok.Getter;

@Getter
public enum UserRoleEnum {

    USER(1, "普通用户"),
    CLEANER(2, "保洁员"),
    ADMIN(3, "管理员");

    private final Integer code;
    private final String desc;

    UserRoleEnum(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static String getDescByCode(Integer code) {
        for (UserRoleEnum r : values()) {
            if (r.code.equals(code)) return r.desc;
        }
        return "未知";
    }
}
