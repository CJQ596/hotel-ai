package com.hotel.system.enums;

import lombok.Getter;

import java.util.Set;

@Getter
public enum CleanStatusEnum {

    PENDING_ASSIGN(1, "待分配", Set.of(2)),
    ASSIGNED(2, "已分配", Set.of(3)),
    IN_PROGRESS(3, "进行中", Set.of(4, 5)),
    FINISHED(4, "已完成", Set.of()),
    ERROR(5, "异常", Set.of(2));

    private final Integer code;
    private final String desc;
    private final Set<Integer> allowedNext;

    CleanStatusEnum(Integer code, String desc, Set<Integer> allowedNext) {
        this.code = code;
        this.desc = desc;
        this.allowedNext = allowedNext;
    }

    public boolean canTransitTo(Integer targetStatus) {
        return allowedNext.contains(targetStatus);
    }

    public static CleanStatusEnum fromCode(Integer code) {
        for (CleanStatusEnum s : values()) {
            if (s.code.equals(code)) return s;
        }
        throw new IllegalArgumentException("无效任务状态: " + code);
    }

    public static String getDescByCode(Integer code) {
        for (CleanStatusEnum s : values()) {
            if (s.code.equals(code)) return s.desc;
        }
        return "未知";
    }
}
