package com.hotel.system.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 工具类
 * <p>负责令牌的生成、解析与校验，区分访问令牌（access）和刷新令牌（refresh）</p>
 */
@Component
public class JwtUtil {

    /**
     * 签名密钥，从配置项 jwt.secret 读取
     */
    @Value("${jwt.secret}")
    private String secret;

    /**
     * 访问令牌有效期（毫秒），从配置项 jwt.access-token-expire 读取
     */
    @Value("${jwt.access-token-expire}")
    private long accessTokenExpire;

    /**
     * 刷新令牌有效期（毫秒），从配置项 jwt.refresh-token-expire 读取
     */
    @Value("${jwt.refresh-token-expire}")
    private long refreshTokenExpire;

    /**
     * 根据密钥构建 HMAC 签名密钥
     *
     * @return 签名密钥
     */
    private SecretKey getSecretKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 生成访问令牌
     *
     * @param userId 用户ID
     * @param phone  手机号
     * @return 访问令牌字符串
     */
    public String generateAccessToken(Long userId, String phone) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("phone", phone);
        claims.put("type", "access");
        return buildToken(claims, accessTokenExpire);
    }

    /**
     * 生成刷新令牌
     *
     * @param userId 用户ID
     * @return 刷新令牌字符串
     */
    public String generateRefreshToken(Long userId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("type", "refresh");
        return buildToken(claims, refreshTokenExpire);
    }

    /**
     * 构建并签名令牌
     *
     * @param claims       令牌载荷
     * @param expirationMs 有效期（毫秒）
     * @return 令牌字符串
     */
    private String buildToken(Map<String, Object> claims, long expirationMs) {
        return Jwts.builder()
                .setClaims(claims)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(getSecretKey())
                .compact();
    }

    /**
     * 解析并验证令牌签名
     *
     * @param token 令牌字符串
     * @return 令牌载荷
     */
    private Claims parseToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSecretKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * 从令牌中获取用户ID
     *
     * @param token 令牌字符串
     * @return 用户ID
     */
    public Long getUserIdFromToken(String token) {
        return parseToken(token).get("userId", Long.class);
    }

    /**
     * 从令牌中获取手机号
     *
     * @param token 令牌字符串
     * @return 手机号
     */
    public String getPhoneFromToken(String token) {
        return parseToken(token).get("phone", String.class);
    }

    /**
     * 校验令牌是否有效（签名正确且未过期）
     *
     * @param token 令牌字符串
     * @return 有效返回 true，令牌为空、签名错误或已过期返回 false
     */
    public boolean validateToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            return false;
        }
        try {
            Claims claims = parseToken(token);
            return !claims.getExpiration().before(new Date());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 获取令牌剩余有效期
     *
     * @param token 令牌字符串
     * @return 剩余毫秒数，已过期或解析失败返回 0
     */
    public long getTokenRemainingMillis(String token) {
        try {
            Claims claims = parseToken(token);
            return Math.max(0, claims.getExpiration().getTime() - System.currentTimeMillis());
        } catch (Exception e) {
            return 0;
        }
    }
}
