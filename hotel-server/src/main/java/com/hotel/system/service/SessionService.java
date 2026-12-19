package com.hotel.system.service;

import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.User;
import com.hotel.system.util.JwtUtil;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 每次登录独立会话，Redis 只保存当前刷新令牌的随机标识。 */
@Service
@RequiredArgsConstructor
public class SessionService {
    public record Profile(Long id, String phone, String username, String avatar, Set<String> permissions) {}
    public record Login(String accessToken, String refreshToken, Profile user) {}

    private static final String PREFIX = "qicheng:session:";
    private static final DefaultRedisScript<Long> ROTATE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
            redis.call('PSETEX', KEYS[1], ARGV[3], ARGV[2])
            return 1
            """, Long.class);

    private final JwtUtil tokens;
    private final UserService users;
    private final RoleService roles;
    private final StringRedisTemplate redis;

    @Value("${jwt.refresh-token-expire}")
    private long ttl;

    private String randomId() {
        return UUID.randomUUID().toString();
    }

    private Login issue(User user, String session, String refreshId) {
        Profile profile = new Profile(user.getId(), user.getPhone(), user.getUsername(),
                user.getAvatar(), roles.getUserPermKeys(user.getId()));
        return new Login(tokens.issue(user.getId(), session, "access", randomId()),
                tokens.issue(user.getId(), session, "refresh", refreshId), profile);
    }

    public Login login(User user) {
        String session = randomId();
        String refresh = randomId();
        Login result = issue(user, session, refresh);
        redis.opsForValue().set(PREFIX + session, refresh, Duration.ofMillis(ttl));
        return result;
    }

    private User activeUser(Claims claims) {
        User user = users.getById(claims.get("userId", Long.class));
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(401, "账号不可用");
        }
        return user;
    }

    public Login refresh(String token) {
        Claims claims = tokens.require(token, "refresh");
        String session = claims.get("sid", String.class);
        if (session == null || claims.getId() == null) throw new BusinessException(401, "请重新登录");
        String next = randomId();
        Login result = issue(activeUser(claims), session, next);
        Long rotated = redis.execute(ROTATE, List.of(PREFIX + session), claims.getId(), next, Long.toString(ttl));
        if (!Long.valueOf(1).equals(rotated)) throw new BusinessException(401, "请重新登录");
        return result;
    }

    public User authenticate(String token) {
        Claims claims = tokens.require(token, "access");
        String session = claims.get("sid", String.class);
        if (session == null || !Boolean.TRUE.equals(redis.hasKey(PREFIX + session))) {
            throw new BusinessException(401, "会话已结束，请重新登录");
        }
        return activeUser(claims);
    }

    public void logout(String token) {
        redis.delete(PREFIX + tokens.require(token, "access").get("sid", String.class));
    }
}
