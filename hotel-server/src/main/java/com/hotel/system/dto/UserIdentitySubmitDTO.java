package com.hotel.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
@Schema(description = "实名认证提交参数")
public class UserIdentitySubmitDTO {

    @NotBlank(message = "真实姓名不能为空")
    @Schema(description = "真实姓名", example = "张三")
    private String realName;

    @NotBlank(message = "证件类型不能为空")
    @Schema(description = "证件类型", example = "ID_CARD")
    private String idCardType;

    @NotBlank(message = "证件号码不能为空")
    @Pattern(regexp = "^[1-9]\\d{5}(19|20)\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])\\d{3}[\\dXx]$|^[a-zA-Z0-9]{6,20}$",
            message = "证件号码格式不正确")
    @Schema(description = "证件号码（身份证18位，支持末位X）", example = "310101199001011234")
    private String idCardNo;
}
