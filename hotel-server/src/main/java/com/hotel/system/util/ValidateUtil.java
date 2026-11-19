package com.hotel.system.util;

public class ValidateUtil {

    /**
     * 身份证号正则校验（18位）
     */
    public static boolean isIdCardValid(String idCard) {
        if (idCard == null || idCard.trim().isEmpty()) {
            return false;
        }
        // 18位：前17位数字，最后一位数字或大写X
        String regex = "^[1-9]\\d{16}[0-9X]$";
        return idCard.matches(regex);
    }

    /**
     * 手机号11位校验
     */
    public static boolean isPhoneValid(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return false;
        }
        String regex = "^1[3-9]\\d{9}$";
        return phone.matches(regex);
    }
}
