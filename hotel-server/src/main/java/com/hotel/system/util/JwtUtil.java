package com.hotel.system.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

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

    public String issue(Long userId, String session, String type, String id) {
        long lifetime = "access".equals(type) ? accessTokenExpire : refreshTokenExpire;
        return Jwts.builder().setId(id)
                .claim("userId", userId)
                .claim("sid", session)
                .claim("type", type)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + lifetime))
                .signWith(getSecretKey()).compact();
    }

    public Claims require(String token, String type) {
        try {
            return Jwts.parserBuilder().setSigningKey(getSecretKey()).require("type", type)
                    .build().parseClaimsJws(token).getBody();
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException ex) {
            throw new com.hotel.system.common.BusinessException(40101, "登录已失效，请重新登录");
        }
    }
}
