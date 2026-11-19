package com.hotel.system.util;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Redis 操作封装（仅保留项目实际使用的 String 型缓存能力）。
 *
 * <p>说明：Hash / 批量 / 过期时间查询等能力当前无任何调用点，已按 YAGNI 移除。
 * 需要时直接注入 {@code RedisTemplate} 使用，或按需在本类补充。
 */
@Component
public class RedisUtil {

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    /** 取值，key 不存在返回 null */
    public Object get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    /** 存值（永久有效） */
    public void set(String key, Object value) {
        redisTemplate.opsForValue().set(key, value);
    }

    /** 存值并指定过期时间（秒） */
    public void setWithExpire(String key, Object value, long timeout) {
        redisTemplate.opsForValue().set(key, value, timeout, TimeUnit.SECONDS);
    }

    /** 删除 key */
    public boolean delete(String key) {
        return Boolean.TRUE.equals(redisTemplate.delete(key));
    }

    /** 判断 key 是否存在 */
    public boolean hasKey(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }
}
