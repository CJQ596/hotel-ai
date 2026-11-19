# Redis 缓存与分布式锁 — 使用文档

---

## 一、模块概览

| 类 | 路径 | 职责 |
|----|------|------|
| `RedisConfig` | `config/RedisConfig.java` | RedisTemplate / StringRedisTemplate / CacheManager Bean 配置 + `@EnableCaching` |
| `RedissonConfig` | `config/RedissonConfig.java` | RedissonClient Bean（单机/哨兵/集群） |
| `RedisUtil` | `util/RedisUtil.java` | 缓存操作封装（String/Hash/批量/原子自增） |
| `LockUtil` | `util/LockUtil.java` | Redisson 分布式锁封装（自动前缀 + 看门狗） |

---

## 二、RedisUtil 方法速查表

> **2026-11-19 清理说明**：Hash 操作、批量操作、`getExpire`、`expire`、`increment/decrement` 共 15 个方法
> 在项目中**从未被调用**，已按 YAGNI 移除。需要时直接注入 `RedisTemplate` / `StringRedisTemplate` 使用。
> 本类现在只负责"String 型缓存的增删查"这一件事。

| 方法 | 参数 | 返回值 | 说明 |
|------|------|--------|------|
| `get(key)` | key: String | Object | 取值，key 不存在返回 null |
| `set(key, value)` | key, value | void | 存值（永久有效） |
| `setWithExpire(key, value, timeout)` | key, value, timeout(秒) | void | 存值 + 过期时间 |
| `delete(key)` | key | boolean | 删除 key |
| `hasKey(key)` | key | boolean | key 是否存在 |

### 项目中的实际用法

| 场景 | 代码位置 | 写法 |
|------|----------|------|
| 权限缓存写入 | `RoleServiceImpl` | `redisUtil.setWithExpire("role:perm:" + roleId, permKeys, 1800)` |
| 权限缓存清除 | `RoleServiceImpl` | `redisUtil.delete("role:perm:" + roleId)` |
| 会员折扣缓存 | `RoomOrderServiceImpl` | `redisUtil.get(discountKey)` → 命中直接返回 |
| 折扣缓存写入 | `MemberPointsServiceImpl` | `redisUtil.setWithExpire(discountKey, discount.toString(), 3600)` |
| JWT 黑名单写入 | `LoginController` | `redisUtil.setWithExpire("blacklist:refresh_token:" + token, "1", remainingMs / 1000)` |
| 黑名单校验 | `LoginController` | `if (redisUtil.hasKey(blackKey)) { ... }` |

> 库存 / 积分的原子扣减**不走本类**，直接使用 `StringRedisTemplate.execute(DefaultRedisScript, ...)`
> 执行 Lua 脚本（见 `RoomOrderServiceImpl`、`MemberPointsServiceImpl`）。

---

## 三、LockUtil 分布式锁使用指南

### 3.1 方法速查

> **2026-11-19 清理说明**：`tryLock` 三个重载、`unlock(String)`、`isHeldByCurrentThread` 在项目中从未被调用，已移除。

| 方法 | 说明 |
|------|------|
| `lock(key)` | 获取锁，等待 30s，持有 10s，看门狗自动续期 |
| `lock(key, waitTime, leaseTime, unit)` | 获取锁，自定义等待/持有时间，leaseTime=-1 启用看门狗 |
| `unlock(RLock lock)` | 释放指定锁对象（仅当前线程持有时才真正释放） |

### 3.2 标准使用模板

```java
@Autowired
private LockUtil lockUtil;

public void createOrder(Long roomTypeId, Integer quantity) {
    String lockKey = "order:" + roomTypeId;

    RLock lock = null;
    try {
        // 1. 获取分布式锁
        lock = lockUtil.lock(lockKey);

        // 2. 执行业务逻辑
        RoomType roomType = roomTypeMapper.selectById(roomTypeId);
        if (roomType.getStock() < quantity) {
            throw new RuntimeException("库存不足");
        }
        roomType.setStock(roomType.getStock() - quantity);
        roomTypeMapper.updateById(roomType);

        // 3. 创建订单...
    } finally {
        // 4. 释放锁
        lockUtil.unlock(lock);
    }
}
```

### 3.3 一个必须注意的坑：锁与事务的边界

`lockUtil` 只是锁的封装，它**不感知 Spring 事务**。如果按下面这样写，锁会在事务提交之前就释放：

```java
@Transactional                      // ← 事务由代理开在方法外
public void createOrder(...) {
    RLock lock = lockUtil.lock(key);
    try {
        // 业务写库
    } finally {
        lockUtil.unlock(lock);      // ← 先解锁
    }
}                                   // ← 代理在这里才 commit，并发窗口出现
```

正确做法是把锁放在事务**外层**（Controller 层，或 `TransactionTemplate` 包住事务代码块），
或者改用数据库条件更新（`UPDATE ... WHERE stock >= n`）来替代分布式锁。
本项目的 `RoomOrderServiceImpl.createOrder` 目前就是上面这种错误写法，已在重构计划 P1 中列为待修项。

### 3.4 锁的 Key 命名规范

| 业务场景 | 锁 Key 示例 |
|----------|-------------|
| 创建订单扣库存 | `order:room_type:{roomTypeId}` |
| 积分扣除 | `points:user:{userId}` |
| 支付回调幂等 | `payment:callback:{orderNo}` |
| 定时任务防重 | `schedule:task:{taskName}` |

> 实际 Redis key 会自动加前缀 `lock:hotel:`，以上 `order:room_type:1` → `lock:hotel:order:room_type:1`

---

## 四、Redis Key 命名规范

```
格式：模块:业务:标识

示例：
  hotel:room:stock:1001          # 房间1001的库存
  user:member:level:1            # 用户1的会员等级
  cache:room_type:list           # 房型列表缓存
  sms:login:13800138000          # 短信验证码
  blacklist:access_token:xxx     # JWT 黑名单
  lock:hotel:order:create:1001   # 分布式锁 key
```

---

## 五、看门狗（Watchdog）原理简述

```
默认加锁（leaseTime = -1）：
  线程获取锁 → 看门狗每 10 秒续期一次（续到 30 秒）
  → 线程执行完毕 → unlock 释放锁并停止看门狗
  → 若线程崩溃未 unlock → 锁最多 30 秒后自动释放

指定 leaseTime（如 10 秒）：
  线程获取锁 → 无看门狗续期 → 10 秒后自动释放
  → 适用于预估执行时间确定的短任务
```

> 推荐：短任务指定 leaseTime，长任务或不确时长的用默认看门狗模式。

---

## 六、注意事项

### 防死锁

1. **始终在 finally 中释放锁**：`lock()` 后的业务代码必须包裹在 try-finally 中
2. **设置合理的 waitTime**：避免线程无限等待，默认 30 秒超时抛异常
3. **看门狗兜底**：即使未主动 unlock，锁也会在 leaseTime 后自动释放

### 锁粒度

4. **锁 KEY 尽量窄**：`lock:hotel:order:room_type:1` 而非 `lock:hotel:order`，减少无意义的竞争。
5. **读写分离**：读多写少的场景用 `RReadWriteLock`（Redisson 提供），本模块暂未封装。

### 缓存

6. **过期时间建议**：
   - 热点数据（房型列表）：30 分钟
   - 会员折扣：1 小时
   - 验证码：5 分钟
   - JWT 黑名单：与 token 剩余有效期一致
7. **缓存穿透**：对于不存在的数据，可缓存 null 值 1 分钟防止穿透（需业务层自行实现）。
8. **缓存雪崩**：基础过期时间加随机偏移量（如 30 分钟 ± 5 分钟），避免同一时刻大批量失效。

### 生产环境

9. **Redis 连接池**：当前配置 `connectionPoolSize=32`，高并发场景可调整。
10. **哨兵/集群**：单机 `file.storage.type` 开发期够用，上线前切换为哨兵或集群模式（代码已预留）。
11. **锁监控**：Redisson 提供 `RLock` 内置监控能力，可通过 `lock.isLocked()` 和 `lock.getHoldCount()` 排查死锁。

---

## 七、配置速查

```yaml
# application.yaml - Redis 相关配置
spring:
  data:
    redis:
      host: localhost
      port: 6379
      database: 0
      timeout: 5000

# Redisson 从 spring.data.redis 自动读取连接信息（RedissonConfig 中配置）
# 若需自定义 Redisson 参数，在 RedissonConfig 中修改：
#   - connectionPoolSize: 连接池大小（默认 32）
#   - connectionMinimumIdleSize: 最小空闲连接（默认 8）
```
