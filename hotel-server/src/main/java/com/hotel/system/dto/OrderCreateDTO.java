package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "创建房间订单请求参数")
public class OrderCreateDTO {

    @NotNull(message = "房型ID不能为空")
    @Schema(description = "房型ID", example = "1")
    private Long roomTypeId;

    @NotNull(message = "入住日期不能为空")
    @Future(message = "入住日期必须是未来日期")
    @Schema(description = "入住日期", example = "2026-05-10")
    private LocalDate checkIn;

    @NotNull(message = "退房日期不能为空")
    @Future(message = "退房日期必须是未来日期")
    @Schema(description = "退房日期", example = "2026-05-12")
    private LocalDate checkOut;

    @Schema(description = "出租类型", example = "日租", defaultValue = "日租")
    private String rentType;
}
