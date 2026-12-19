package com.hotel.system.booking;

import com.hotel.system.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;

class StayDatesTest {
    private final LocalDate today = LocalDate.now(StayDates.ZONE);

    @Test
    void includesTodayAndExcludesDeparture() {
        assertThat(new StayDates(today, today.plusDays(1)).nights()).containsExactly(today);
        assertThat(new StayDates(today.plusDays(60), today.plusDays(90)).nights()).hasSize(30);
    }

    @Test
    void rejectsInvalidRangesBeforeExpansion() {
        invalid(null, today);
        invalid(today, null);
        invalid(today.minusDays(1), today);
        invalid(today, today);
        invalid(today.plusDays(1), today);
        invalid(today, today.plusDays(31));
        invalid(today.plusDays(89), today.plusDays(91));
        invalid(today, LocalDate.MAX);
    }

    private void invalid(LocalDate start, LocalDate end) {
        assertThatThrownBy(() -> new StayDates(start, end)).isInstanceOf(BusinessException.class);
    }
}
