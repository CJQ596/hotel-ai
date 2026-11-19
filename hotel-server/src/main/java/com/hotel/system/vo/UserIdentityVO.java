package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "用户实名信息VO（脱敏）")
public class UserIdentityVO {

    @Schema(description = "真实姓名（脱敏）", example = "张*")
    private String realName;

    @Schema(description = "证件类型描述", example = "身份证")
    private String idCardTypeDesc;

    @Schema(description = "证件号码（脱敏）", example = "310**** **** **** 34")
    private String idCardNoMask;

    @Schema(description = "认证状态码 1未认证 2已认证 3审核中")
    private Integer verifyStatus;

    @Schema(description = "认证状态描述")
    private String verifyStatusDesc;

    @Schema(description = "认证通过时间")
    private LocalDateTime verifyTime;
}
