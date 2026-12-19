package com.hotel.system.util;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 密码工具类
 * <p>基于 BCrypt 提供密码加密、校验及强度检查</p>
 */
@Component
public class PasswordUtil {

    /**
     * BCrypt 编码器，线程安全，全局复用
     */
    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    /**
     * 对明文密码进行加密
     *
     * @param rawPassword 明文密码
     * @return 加密后的密码（BCrypt 哈希）
     */
    public String encode(String rawPassword) {
        return ENCODER.encode(rawPassword);
    }

    /**
     * 校验明文密码与已加密密码是否匹配
     *
     * @param rawPassword     明文密码
     * @param encodedPassword 数据库中的加密密码
     * @return 匹配返回 true，任一参数为空时返回 false
     */
    public boolean matches(String rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        return ENCODER.matches(rawPassword, encodedPassword);
    }

    /**
     * 检查密码强度：长度不少于 8 位，且同时包含字母和数字
     *
     * @param password 待检查的密码
     * @return 满足强度要求返回 true，否则返回 false
     */
    public boolean isStrong(String password) {
        if (password == null || password.length() < 8) {
            return false;
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : password.toCharArray()) {
            if (Character.isLetter(c)) {
                hasLetter = true;
            }
            if (Character.isDigit(c)) {
                hasDigit = true;
            }
        }
        return hasLetter && hasDigit;
    }
}
