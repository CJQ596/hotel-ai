package com.hotel.system.enums;

import lombok.Getter;

@Getter
public enum OrderStatusEnum {

    WAIT_PAY(1, "待支付"),
    PAID_CONFIRM(2, "已支付待确认"),
    CONFIRMED(3, "已确认"),
    CHECK_IN(4, "入住中"),
    FINISH(5, "已完成"),
    CANCEL(6, "已取消"),
    REFUND(7, "已退款");

    private final Integer code;
    private final String desc;

    OrderStatusEnum(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static String getDescByCode(Integer code) {
        for (OrderStatusEnum s : values()) {
            if (s.code.equals(code)) return s.desc;
        }
        return "未知";
    }
}
