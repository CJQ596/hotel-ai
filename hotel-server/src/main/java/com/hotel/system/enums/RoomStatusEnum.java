package com.hotel.system.enums;

import lombok.Getter;

@Getter
public enum RoomStatusEnum {

    FREE(1, "空闲"),
    OCCUPIED(2, "已入住"),
    CLEANING(3, "清扫中"),
    REPAIR(4, "维修中");

    private final Integer code;
    private final String desc;

    RoomStatusEnum(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
