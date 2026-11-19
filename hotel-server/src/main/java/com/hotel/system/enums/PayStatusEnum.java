package com.hotel.system.enums;

import lombok.Getter;

@Getter
public enum PayStatusEnum {

    UNPAID(0, "未支付"),
    PAID(1, "已支付"),
    REFUNDED(2, "已退款");

    private final Integer code;
    private final String desc;

    PayStatusEnum(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static String getDescByCode(Integer code) {
        for (PayStatusEnum s : values()) {
            if (s.code.equals(code)) return s.desc;
        }
        return "未知";
    }
}
