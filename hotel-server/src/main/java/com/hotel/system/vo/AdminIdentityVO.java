package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "管理端实名认证审核列表VO")
public class AdminIdentityVO {

    @Schema(description = "记录ID")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "用户手机号")
    private String phone;

    @Schema(description = "真实姓名")
    private String realName;

    @Schema(description = "证件类型")
    private String idCardType;

    @Schema(description = "证件号码（明文）")
    private String idCardNo;

    @Schema(description = "认证状态 1未认证 2已认证 3审核中")
    private Integer verifyStatus;

    @Schema(description = "认证状态描述")
    private String verifyStatusDesc;

    @Schema(description = "认证通过时间")
    private LocalDateTime verifyTime;

    @Schema(description = "提交时间")
    private LocalDateTime createTime;
}
