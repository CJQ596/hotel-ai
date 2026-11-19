package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "用户端房型详情VO")
public class RoomTypeDetailVO extends RoomTypeVO {

    @Schema(description = "评论数量")
    private Integer commentCount;

    @Schema(description = "评分均值(1-5)")
    private Double avgScore;

    @Schema(description = "该房型下空闲房间号列表")
    private List<String> roomNums;
}
