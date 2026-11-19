package com.hotel.system.controller;

import com.hotel.system.common.R;
import com.hotel.system.dto.UserIdentitySubmitDTO;
import com.hotel.system.service.UserIdentityService;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.UserIdentityVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "用户端-实名认证")
@RestController
@RequestMapping("/user/identity")
public class UserIdentityController {

    @Autowired
    private UserIdentityService userIdentityService;

    @Operation(summary = "提交实名认证")
    @PostMapping("/submit")
    public R<String> submit(@Valid @RequestBody UserIdentitySubmitDTO dto) {
        Long userId = UserContext.getUserId();
        userIdentityService.submitIdentity(userId, dto.getRealName(),
                dto.getIdCardType(), dto.getIdCardNo());
        return R.success("实名信息提交成功，等待审核");
    }

    @Operation(summary = "查询我的实名认证状态")
    @GetMapping("/info")
    public R<UserIdentityVO> info() {
        Long userId = UserContext.getUserId();
        UserIdentityVO vo = userIdentityService.getIdentityInfo(userId);
        return R.success(vo);
    }
}
