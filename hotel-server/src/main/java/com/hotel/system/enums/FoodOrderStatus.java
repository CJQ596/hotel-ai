package com.hotel.system.enums;

import lombok.Getter;

/**
 * 点餐订单状态枚举
 * 0待支付 1待接单 2配送中 3已送达 4已取消
 */
@Getter
public enum FoodOrderStatus {

    WAIT_PAY(0, "待支付"),
    WAIT_ACCEPT(1, "待接单"),
    DELIVERING(2, "配送中"),
    FINISHED(3, "已送达"),
    CANCELLED(4, "已取消");

    private final Integer code;
    private final String desc;

    FoodOrderStatus(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static String getDescByCode(Integer code) {
        for (FoodOrderStatus s : values()) {
            if (s.code.equals(code)) return s.desc;
        }
        return "未知";
    }
}