package com.hotel.system.booking;

import com.hotel.system.common.BusinessException;
import com.hotel.system.util.ValidateUtil;

public record Guest(String name, String phone, String idCard) {
    public void validate() {
        if (name == null || name.isBlank() || name.length() > 30
                || !ValidateUtil.isPhoneValid(phone) || !ValidateUtil.isIdCardValid(idCard)) {
            throw new BusinessException("请填写住客姓名、11 位手机号和 18 位证件号码");
        }
    }
}
