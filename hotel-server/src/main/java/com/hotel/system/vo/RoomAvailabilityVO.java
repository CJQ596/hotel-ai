package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
@Schema(description = "房型按日库存可用性")
public class RoomAvailabilityVO {

    @Schema(description = "房型ID")
    private Long roomTypeId;

    @Schema(description = "入住日期")
    private LocalDate checkIn;

    @Schema(description = "退房日期（不含）")
    private LocalDate checkOut;

    @Schema(description = "区间内最少剩余（0 即满房，决定能否下单）")
    private Integer minAvailable;

    @Schema(description = "各日库存明细")
    private List<DayStock> days;

    @Data
    @Schema(description = "单日库存")
    public static class DayStock {

        @Schema(description = "营业日")
        private LocalDate date;

        @Schema(description = "当日可售总量")
        private Integer total;

        @Schema(description = "当日已占用")
        private Integer booked;

        @Schema(description = "当日剩余")
        private Integer available;
    }
}
