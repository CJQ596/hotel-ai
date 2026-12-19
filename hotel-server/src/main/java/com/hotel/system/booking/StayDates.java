package com.hotel.system.booking;

import com.hotel.system.common.BusinessException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** 酒店营业日含入住日，不含退房日。展开日期前必须完成上限检查。 */
public record StayDates(LocalDate checkIn, LocalDate checkOut) {
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public static final int WINDOW = 90;

    public StayDates {
        LocalDate today = LocalDate.now(ZONE);
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new BusinessException("请选择有效的入住和退房日期");
        }
        if (checkIn.isBefore(today) || checkOut.isAfter(today.plusDays(WINDOW))) {
            throw new BusinessException("请选择今天起 90 天内的日期");
        }
        if (ChronoUnit.DAYS.between(checkIn, checkOut) > 30) {
            throw new BusinessException("单次预订最多 30 晚");
        }
    }

    public List<LocalDate> nights() {
        return checkIn.datesUntil(checkOut).toList();
    }
}
