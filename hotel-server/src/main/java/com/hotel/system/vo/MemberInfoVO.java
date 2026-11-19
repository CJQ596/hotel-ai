package com.hotel.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "会员信息")
public class MemberInfoVO {

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "当前等级名称")
    private String levelName;

    @Schema(description = "当前等级ID")
    private Long levelId;

    @Schema(description = "可用积分")
    private Integer points;

    @Schema(description = "累计积分")
    private Integer totalPoints;

    @Schema(description = "会员折扣")
    private BigDecimal discount;

    @Schema(description = "下一等级所需积分(已是最高级则为null)")
    private Integer nextLevelPoints;

    @Schema(description = "下一等级名称")
    private String nextLevelName;
}
