package com.hotel.system.util;
import com.hotel.system.common.BusinessException;

import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Redisson 分布式锁封装（自动加 {@code lock:hotel:} 前缀）。
 *
 * <p>说明：tryLock / unlock(String) / isHeldByCurrentThread 当前无任何调用点，已按 YAGNI 移除。
 */
@Slf4j
@Component
public class LockUtil {

    private static final String LOCK_PREFIX = "lock:hotel:";

    @Autowired
    private RedissonClient redissonClient;

    /**
     * 获取锁（默认等待 30 秒，持有 10 秒后自动释放）
     *
     * @param key 锁标识（实际 key = lock:hotel:{key}）
     */
    public RLock lock(String key) {
        return lock(key, 30, 10, TimeUnit.SECONDS);
    }

    /**
     * 获取锁（自定义等待时间和持有时间）
     *
     * @param key       锁标识
     * @param waitTime  最大等待时间
     * @param leaseTime 持有时间（到期自动释放，设为 -1 则启用看门狗自动续期）
     * @param unit      时间单位
     */
    public RLock lock(String key, long waitTime, long leaseTime, TimeUnit unit) {
        String fullKey = LOCK_PREFIX + key;
        RLock lock = redissonClient.getLock(fullKey);
        try {
            boolean acquired = lock.tryLock(waitTime, leaseTime, unit);
            if (acquired) {
                log.debug("获取锁成功: {}", fullKey);
            } else {
                log.warn("获取锁超时: {}", fullKey);
                throw new BusinessException("系统繁忙，请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException("获取锁被中断: " + fullKey, e);
        }
        return lock;
    }

    /** 释放指定锁对象（仅当前线程持有时才释放） */
    public void unlock(RLock lock) {
        if (lock != null && lock.isLocked() && lock.isHeldByCurrentThread()) {
            lock.unlock();
            log.debug("释放锁: {}", lock.getName());
        }
    }
}
