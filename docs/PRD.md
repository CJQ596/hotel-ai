# PRD · 酒店预订系统（v1）

> **版本**：v2.0 · 2026-11-19
> **性质**：可执行的 v1 需求规格，不是愿望清单。v2 及以后的能力统一放在第 14 章"待办"。
> **数据定义**：ER 图与 [hotel_db.sql](hotel_db.sql)（29 表 / 40 外键）对应；v1 只使用其中一部分表，其余为 v2 预留，已在 9.3 标注。
> **现状差距**：见 [重构评估与路线图.md](重构评估与路线图.md)

## 变更记录

| 版本 | 变更 | 原因 |
|---|---|---|
| v1.0 | 初版，15 个模块、70+ 需求 | — |
| **v2.0** | 收敛为 v1（6 个模块、25 条需求），其余移入 v2 待办 | 70 条需求一个人 8 周做不完，需要真实可交付的最小集 |
| v2.0 | 修复 5 处硬伤 | 取消已支付订单无出路、库存日历无生成机制、AI 房间绑定缺失、验证码无发送通道、多酒店角色无法落地 |
| v2.0 | 补充 6 条缺失需求 | 取消政策、营业日历、时区边界、演示数据、容器卷、超卖风险声明 |
| v2.0 | 验收标准改为可执行 | 原"P99 < 500ms"是拍出来的数字，无法验证 |
| v2.0 | 需求增加"来源"标注 | 区分 用户需求 / 技术正确性 / 展示性，避免为"显得专业"做没人用的功能 |

---

## 0. 一句话

> 用户能按日期查到**真实可售**的房、下单、支付、办入住、退房；酒店方能查订单、管房态。
> 第一版只做这条主链路——**做对，不是做全**。

**v1 成功的唯一标准**：订 3 晚，系统准确占用这 3 天；并发抢最后一间不超卖；退订只释放这 3 天。

---

## 1. 范围

### 1.1 v1 做什么

| 模块 | 内容 | 需求数 |
|---|---|---|
| M1 认证 | 手机号登录、双 Token、退出失效 | 4 |
| M2 查房与预订 | 营业日历、按日可用房、区间校验、按日扣减、超时释放 | 9 |
| M3 支付与订单 | 模拟支付、幂等、订单归属、列表与详情、取消规则 | 6 |
| M4 入住房态 | 多住客登记、入住、退房、房态流转 | 4 |
| M5 平台能力 | 统一错误模型、分页、CORS、文件上传、权限拦截 | 5 |
| M6 演示能力 | 种子数据、演示模式开关 | 2 |

### 1.2 明确不做（v1）

| 不做 | 理由 |
|---|---|
| 真实短信发送 | 需服务商 + 备案；v1 用演示验证码，配置项隔离（见 FR-A-01） |
| 真实支付渠道 | 无法接入商户资质；v1 用模拟支付 |
| **已支付订单的取消与退款** | v1 没有退款能力，就不开放这个入口，避免"钱卡住"（见 13.1） |
| 积分、优惠券、会员折扣 | 三种优惠叠加规则没定清就实现，等于埋账务 bug。v1 价格 = 房价 × 间夜，无任何优惠 |
| 多酒店的数据权限 | `user` 无 `hotel_id`，做不了"前台只看本店订单"。v1 员工账号全局可见 |
| 实名认证 | 无用户价值（演示时不会被拦），成本高。v2 |
| 保洁、点餐、评论、收藏、积分 | 全部 v2 |
| AI 服务 | v2，且必须等订单域稳定后才启动 |
| 多租户、微服务、分库分表 | 不属于本期任何版本 |

---

## 2. 需求来源标注

每条需求标一个来源，**"展示"类不进 v1**：

| 标注 | 含义 | 判断标准 |
|---|---|---|
| `用户` | 少了用户会难受 | 主链路的一部分 |
| `技术` | 少了会出错 | 不变量、幂等、越权、迁移 |
| `展示` | 少了没人发现，只为简历好看 | **一律 v2** |

v1 的 30 条需求里：`用户` 16 条、`技术` 12 条、`展示` 2 条（仅演示相关的种子数据与开关）。

---

## 3. 角色与权限（v1 简化版）

| 角色 | 能做什么 |
|---|---|
| 游客 | 浏览酒店与房型（未登录） |
| 用户 | 下单、支付、查看/取消自己的订单 |
| 员工 | 查看全部订单、办理入住/退房、管理房态与房型 |
| 管理员 | 员工权限 + 用户与角色管理 |

**v1 的取舍**：

- 只有 **3 个角色**（用户 / 员工 / 管理员）。原设计 5 个角色（前台、保洁、运营细分）v1 无人力维护
- **不做权限管理 UI**。20 项权限已在种子数据里，v1 只在拦截器里校验，管理界面 v2 再做
- **不做数据范围隔离**。员工能看到所有酒店订单，属 v1 已知限制（见 13.2）
- 已删除 `user.role` 列的"管理员硬编码短路"，一律走 RBAC

v1 实际生效的权限：

```
order:manage        payment:manage      customer:manage
room:manage         room:type:manage    hotel:manage
```

---

## 4. v1 功能需求

> 编号 `FR-<模块>-<序号>`。优先级只有两档：**P0 必做 / P1 时间允许**。

### M1 · 认证

| 编号 | 需求 | 来源 | 优先级 |
|---|---|---|---|
| FR-A-01 | 手机号 + 验证码登录，用户不存在时自动注册。**v1 为演示模式：验证码由配置项 `app.auth.demo-code` 指定**；该配置关闭且未接短信服务商时，应用启动失败（禁止静默降级） | 用户 | P0 |
| FR-A-02 | 签发 access（30 分钟）+ refresh（7 天），refresh 旋转 | 技术 | P0 |
| FR-A-03 | 退出登录后 token 真正失效：校验时必须查 Redis 黑名单 | 技术 | P0 |
| FR-A-04 | 登录响应使用 DTO，不得包含密码哈希 | 技术 | P0 |

### M2 · 查房与预订 ★核心

| 编号 | 需求 | 来源 | 优先级 |
|---|---|---|---|
| FR-C-01 | **营业日历生成**：每日 00:10 滚动生成未来 90 天的 `room_type_inventory`，`total` = 该房型未删除房间数。首次启动立即执行一次 | 技术 | P0 |
| FR-C-02 | **日历兜底**：查询到某日期缺行时，按当前房间数**实时计算**返回（只读，不写库），并打 WARN。保证新库导入后可直接演示 | 技术 | P0 |
| FR-C-03 | **房间数变更**：房间增删或房型变更后，重算未来 90 天内 `booked < total` 的日期；已售罄日期不动 | 技术 | P1 |
| FR-C-04 | 按 `(roomTypeId, checkIn, checkOut)` 返回每日可售量，区间 `[checkIn, checkOut)`，间夜数 = 日期差 | 用户 | P0 |
| FR-C-05 | 下单时对区间内**每一天**按日期升序执行 `UPDATE ... SET booked=booked+1 WHERE booked < total`，任一天失败整单回滚。**升序是为了避免并发死锁** | 技术 | P0 |
| FR-C-06 | 下单同时写 `order_room_hold`（每天一行）。待支付订单 30 分钟未支付，定时任务按占用明细逐日释放 | 技术 | P0 |
| FR-C-07 | 下单校验：`checkOut > checkIn`、间夜数 ≤ 30、房型在售、不得订今天之前的日期 | 用户 | P0 |
| FR-C-08 | 价格 = 房型价 × 间夜数，v1 无任何优惠。**支付时不得重新计算价格**（价格唯一写入点是下单） | 技术 | P0 |
| FR-C-09 | 物理房间（`room_id`）延后到支付成功后分配；下单阶段不占用房间 | 技术 | P0 |

### M3 · 支付与订单

| 编号 | 需求 | 来源 | 优先级 |
|---|---|---|---|
| FR-D-01 | 模拟支付。支付方式用策略接口，v1 只有 `SIMULATION` 实现 | 用户 | P0 |
| FR-D-02 | **支付幂等**：`UPDATE room_order SET order_status=2 WHERE id=? AND order_status=1 AND user_id=?`，影响行数为 0 返回 409 | 技术 | P0 |
| FR-D-03 | 支付成功写入 `payment` 记录，`transaction_id` 唯一 | 技术 | P0 |
| FR-D-04 | 订单详情必须校验归属：`order.user_id == 当前用户`，否则返回 404（不暴露存在性） | 技术 | P0 |
| FR-D-05 | 我的订单分页（按状态筛选）；管理端订单分页（按订单号 / 状态 / 日期） | 用户 | P0 |
| FR-D-06 | 取消规则：**仅待支付订单可取消**。已支付订单不提供取消入口，界面提示"请联系前台" | 用户 | P0 |

### M4 · 入住与房态

| 编号 | 需求 | 来源 | 优先级 |
|---|---|---|---|
| FR-E-01 | 入住登记：一单可登记多位住客（姓名/手机/证件）；证件号 AES 加密，查询脱敏 | 用户 | P0 |
| FR-E-02 | 办理入住：订单 `已支付 → 入住中`，房间 `→ 已入住`；校验订单状态与房间归属 | 用户 | P0 |
| FR-E-03 | 办理退房：订单 `入住中 → 已完成`，房间 `→ 空闲` | 用户 | P0 |
| FR-E-04 | 房态只表示**物理状态**（空闲/已入住/清扫中/维修中），绝不用来表达"被预订" | 技术 | P0 |

### M5 · 平台能力

| 编号 | 需求 | 来源 | 优先级 |
|---|---|---|---|
| FR-P-01 | 统一返回体 + `BusinessException` + 错误码；禁止把业务错误兜底成 500 | 技术 | P0 |
| FR-P-02 | 分页真正生效（`PaginationInnerInterceptor`），`total` 正确 | 技术 | P0 |
| FR-P-03 | CORS（或前端走 Vite 代理），前端可直连 | 技术 | P0 |
| FR-P-04 | 文件上传：扩展名 + MIME + 魔数三重校验；本地存储为默认；路径穿越必须拒绝；上传需登录 | 用户 | P0 |
| FR-P-05 | 权限拦截：`@RequiresPerm` 与种子数据 key 严格一致；管理员不硬编码放行 | 技术 | P0 |

### M6 · 演示能力

| 编号 | 需求 | 来源 | 优先级 |
|---|---|---|---|
| FR-X-01 | 种子数据脚本：2 家酒店、3 个房型、5 个房间、未来 90 天库存、1 个已完成订单（含住客） | 展示 | P0 |
| FR-X-02 | 演示模式开关 `app.demo.enabled`：开启后启用固定验证码与模拟支付 | 展示 | P0 |

---

## 5. 核心不变量

> 测试用例第一优先级。任何一条被破坏，就是 P0 缺陷。

| 编号 | 不变量 | 验证方式 |
|---|---|---|
| **I1** | 任意 `(room_type_id, biz_date)`：`0 ≤ booked ≤ total` | 并发压测后 SQL 断言 |
| **I2** | 订单的 `order_room_hold` 行数 = `days` = 间夜数 | 下单后断言 |
| **I3** | 取消订单只释放该订单占用的日期，其他日期与其他订单不受影响 | 部分退订用例 |
| **I4** | 同一订单只能从"待支付"迁移到"已支付"一次 | 重复支付请求 |
| **I5** | 订单状态只能沿状态机迁移 | 状态机单测 |
| **I6** | v1：`实付 = 房型价 × 间夜数`。**引入任何优惠后，必须能拆成"原价 / 折扣 / 抵扣 / 实付"四项分别核对** | 金额对账用例 |
| **I7** | 用户只能读写自己的订单与住客记录 | 越权用例 |
| **I8** | 房号在**同一酒店内**唯一，跨酒店可重复 | 唯一键 |

---

## 6. 状态机

### 6.1 订单（v1 只使用 1 / 2 / 4 / 5 / 6）

```mermaid
stateDiagram-v2
    [*] --> 待支付
    待支付 --> 已支付 : 支付成功
    待支付 --> 已取消 : 用户取消
    待支付 --> 已取消 : 30 分钟超时
    已支付 --> 入住中 : 办理入住
    入住中 --> 已完成 : 办理退房
    已取消 --> [*]
    已完成 --> [*]
```

编码：`1 待支付 / 2 已支付 / 4 入住中 / 5 已完成 / 6 已取消`
保留未启用：`3 已确认`（v2 人工确认）、`7 已退款`（v2 退款）

**v1 没有"已支付 → 已取消 / 已退款"这条边**，这是刻意为之：没有退款能力就不开放取消入口。

### 6.2 房态（物理状态）

```mermaid
stateDiagram-v2
    [*] --> 空闲
    空闲 --> 已入住 : 办理入住
    已入住 --> 清扫中 : 办理退房
    清扫中 --> 空闲 : 清扫完成
    空闲 --> 维修中 : 报修
    维修中 --> 空闲 : 修复完成
```

> v1 没有保洁模块，"清扫中 → 空闲"暂由员工手工置位。

---

## 7. 关键流程

### 7.1 营业日历生成（解决"查房永远是 0"）

```mermaid
sequenceDiagram
    autonumber
    participant T as 定时任务(每日 00:10)
    participant D as MySQL

    T->>D: 统计每个房型的未删除房间数
    loop 未来 90 天 × 每个房型
        T->>D: INSERT IGNORE room_type_inventory(room_type_id, biz_date, total)
    end
    Note over T,D: 已存在的行不覆盖 booked，避免抹掉在售订单的占用
```

### 7.2 下单（按日扣减）

```mermaid
sequenceDiagram
    autonumber
    participant U as 用户
    participant A as API
    participant D as MySQL

    U->>A: POST /api/bookings
    A->>A: 校验日期区间 / 间夜数不超过 30 / 房型在售
    A->>D: BEGIN
    loop 按 biz_date 升序，每日一次
        A->>D: UPDATE room_type_inventory SET booked=booked+1 WHERE room_type_id=? AND biz_date=? AND booked<total
        alt 影响行数 = 0
            A->>D: ROLLBACK
            A-->>U: 409 该日期已满
        end
    end
    A->>D: INSERT room_order
    A->>D: INSERT order_room_hold 每日一行
    A->>D: COMMIT
    A-->>U: 201 待支付
```

**为什么按日期升序**：两个订单若以不同顺序锁行会互等死锁，统一升序可显著降低死锁概率。

### 7.3 支付（幂等）

```mermaid
sequenceDiagram
    autonumber
    participant U as 用户
    participant A as API
    participant D as MySQL

    U->>A: POST /api/orders/{id}/pay
    A->>D: UPDATE room_order SET order_status=2 WHERE id=? AND order_status=1 AND user_id=?
    alt 影响行数 = 0
        A-->>U: 409 订单不可支付
    else 影响行数 = 1
        A->>D: INSERT payment(transaction_id 唯一)
        A->>D: 分配物理房间 room_id
        A-->>U: 200 支付成功
    end
```

### 7.4 超时未支付自动取消

```mermaid
sequenceDiagram
    autonumber
    participant T as 定时任务(每分钟)
    participant D as MySQL

    T->>D: SELECT 待支付且超 30 分钟 LIMIT 100
    loop 每单
        T->>D: UPDATE room_order SET order_status=6 WHERE id=? AND order_status=1
        alt 影响行数 = 1
            T->>D: 按 order_room_hold 逐日 booked = booked - 1
            T->>D: DELETE order_room_hold WHERE order_no=?
        end
    end
```

---

## 8. 系统架构

```mermaid
flowchart LR
    subgraph CS [客户端]
        WEB[Vue 3 用户端 / 管理端]
    end
    subgraph API [Java 后端 Spring Boot 3]
        AUTH[鉴权过滤器]
        DOMAIN[领域模块<br/>identity / catalog / booking / guest]
    end
    DB[(MySQL 8<br/>唯一真源)]
    CACHE[(Redis<br/>只读缓存)]

    WEB -->|HTTPS JSON| AUTH
    AUTH --> DOMAIN
    DOMAIN --> DB
    DOMAIN --> CACHE
```

### 8.1 技术约束

| 项 | 约束 |
|---|---|
| 形态 | 模块化单体，按限界上下文分包，不拆微服务 |
| 鉴权 | Spring Security + JWT，一个过滤器，权限走 `@PreAuthorize` |
| 数据 | MySQL 8 + Flyway 迁移，禁止手工改库 |
| 缓存 | Redis **只做读缓存**，不参与扣减 |
| 前端 | Vue 3 + Vite + TS + Pinia + Element Plus，类型由 OpenAPI 生成 |
| 部署 | Docker Compose 一条命令起 |

### 8.2 明确禁止

- ❌ Redis 计数器当库存真源
- ❌ `@Transactional` 方法体内加分布式锁（锁先于提交释放）
- ❌ 订单号用"当天最大号 + 1"
- ❌ `catch (Exception)` 统一返回 500
- ❌ 密钥写进 `application.yaml`
- ❌ Controller 依赖具体存储实现类

---

## 9. 数据模型

### 9.1 酒店 / 库存 / 房间（v1 核心）

```mermaid
erDiagram
    HOTEL ||--o{ ROOM_TYPE : 拥有
    HOTEL ||--o{ ROOM : 拥有
    ROOM_TYPE ||--o{ ROOM : 包含
    ROOM_TYPE ||--o{ ROOM_TYPE_INVENTORY : 按日库存
    ROOM_ORDER ||--o{ ORDER_ROOM_HOLD : 按日占用
    ROOM_TYPE ||--o{ ORDER_ROOM_HOLD : 被占用
    ROOM ||--o{ ROOM_ORDER : 支付后分配

    ROOM_TYPE {
        bigint id PK
        bigint hotel_id FK
        varchar type_name
        decimal price
        tinyint status
    }
    ROOM_TYPE_INVENTORY {
        bigint id PK
        bigint room_type_id FK
        date biz_date
        int total
        int booked
        int version
    }
    ORDER_ROOM_HOLD {
        bigint id PK
        varchar order_no FK
        bigint room_type_id FK
        date biz_date
    }
```

### 9.2 用户 / 订单 / 支付（v1）

```mermaid
erDiagram
    USER ||--o{ ROOM_ORDER : 下单
    ROOM_ORDER ||--o{ PAYMENT : 支付流水
    ROOM_ORDER ||--o{ HOTEL_CUSTOMER : 入住登记
    ROOM_ORDER ||--o{ ORDER_ROOM_HOLD : 占用
    USER ||--o{ USER_ROLE : 拥有角色
    ROLE ||--o{ USER_ROLE : 被授予
    ROLE ||--o{ ROLE_PERMISSION : 拥有权限
    PERMISSION ||--o{ ROLE_PERMISSION : 被授予

    ROOM_ORDER {
        bigint id PK
        varchar order_no UK
        bigint user_id FK
        bigint room_type_id FK
        bigint room_id FK
        date check_in
        date check_out
        int days
        decimal total_price
        decimal pay_price
        tinyint order_status
        tinyint pay_status
    }
    PAYMENT {
        bigint id PK
        varchar order_no FK
        varchar transaction_id UK
        decimal pay_amount
        tinyint status
    }
```

### 9.3 表的使用状态

| 表 | v1 | 说明 |
|---|---|---|
| `hotel` `room_type` `room` | 用 | 基础数据 |
| `room_type_inventory` `order_room_hold` | 用 | 库存真源 |
| `user` `user_role` `role` `permission` `role_permission` | 用 | 认证与权限 |
| `room_order` `payment` `hotel_customer` | 用 | 订单与住客 |
| `sys_log` | 可不用 | v1 不强制，v2 补 |
| `user_identity` | 空置 | 实名认证 v2 |
| `member_level` `user_member` `points_record` `coupon` | 空置 | 会员与积分 v2 |
| `comment*` `collect*` | 空置 | 评论与收藏 v2 |
| `food_product` `food_order` `food_order_item` | 空置 | 点餐 v2 |
| `clean_task` | 空置 | 保洁 v2 |

> 空置表**保留在建表脚本里**。理由：DDL 成本为零，避免 v2 再迁移一次；但 v1 的接口与测试**不得依赖**它们。

---

## 10. 非功能需求

| 编号 | 类别 | 要求（可测） |
|---|---|---|
| NFR-01 | 正确性 | 50 并发抢同一房型最后一间：**成功恰好 1 单**，其余 409，**不出现 5xx** |
| NFR-02 | 性能 | v1 先测基线（下单 / 查房 / 订单列表各 50 并发），把实测 P95 写入文档作为基线；**不预设无法验证的目标值** |
| NFR-03 | 安全 | 密钥零硬编码；密码 BCrypt；证件号 AES；上传三重校验；下载防穿越；业务错误不暴露堆栈 |
| NFR-04 | 越权 | 用户态接口全量校验归属，提供越权测试用例 |
| NFR-05 | 可观测 | 请求带 `trace_id`；下单、支付、入住、退房四个动作打点 |
| NFR-06 | 可维护 | 覆盖 I1–I8 的自动化测试；一条命令跑通 |
| NFR-07 | 可部署 | `docker compose up` 从零启动；Flyway 自动建表；**`uploads/` 必须挂载为 volume**，容器重建不丢图 |
| NFR-08 | 时间边界 | 所有 `biz_date` 以**酒店所在地**日期为准；v1 全部酒店固定 `Asia/Shanghai`，跨时区 v2 再议 |

---

## 11. 验收标准

| 编号 | 验收项 | 判定方式（可执行） |
|---|---|---|
| **A1** | 订 3 晚 | 下单成功；`order_room_hold` 恰好 3 行；对应 3 天 `booked` 各 +1 |
| **A2** | 退订只释放本单 | 对 A1 的订单执行超时取消；3 天 `booked` 各 −1；相邻日期不变 |
| **A3** | 不超卖 | 50 并发抢 `total=1` 的最后一天；成功单数 = 1，`booked ≤ total`，无 5xx |
| **A4** | 支付幂等 | 同一订单并发 2 次支付；只产生 1 条 `payment`，状态只变一次 |
| **A5** | 越权 | 用户 B 请求用户 A 的订单详情 / 支付 / 取消 → 404 |
| **A6** | 分页 | 造 100 条订单，`pageSize=10` 返回 10 条且 `total=100` |
| **A7** | 主链路 | 登录 → 查房 → 下单 → 支付 → 入住 → 退房，全程无 5xx |
| **A8** | 新库可演示 | 空库导入 SQL + 启动 → 直接能查房并下单（验证 FR-C-02 兜底） |

---

## 12. 交付物

- [ ] `openapi.yaml`（契约，前后端与 v2 的 AI 共同依赖）
- [ ] Flyway `V1__init.sql`（由 `hotel_db.sql` 拆分）
- [ ] `docker-compose.yml`（mysql + redis + api + web，含 uploads volume）
- [ ] 自动化测试（覆盖 I1–I8）
- [ ] 基线压测记录（NFR-02）
- [ ] 种子数据脚本（FR-X-01）
- [ ] README（架构图 + 启动步骤 + 5 分钟演示脚本）
- [ ] 本文档随实现同步更新

---

## 13. 已知风险与遗留

### 13.1 已支付订单不能取消（有意为之）

v1 没有退款能力，因此**不向用户提供已支付订单的取消入口**。
影响：用户支付后悔只能线下联系前台。这是可接受的取舍——**比"能点取消但钱退不出来"要好**。
v2 补退款时需同步补：`payment` 退款记录、`order_status=7`、库存回滚。

### 13.2 员工能看到所有酒店的订单

`user` 表没有 `hotel_id`，无法表达"前台属于哪家酒店"。
影响：多酒店场景下权限是"假隔离"。v1 用单酒店演示不受影响；v2 需新增 `user_hotel` 关联表。

### 13.3 超卖补偿缺失

即使库存模型正确，现实仍会有 overbooking（房间维修、延期退房）。
v1 不处理"到店无房"的补偿流程。v2 需要：升级房型 / 安排他店 / 赔付记录。

### 13.4 无通知能力

预订成功、临近入住、取消成功都没有通知。
v1 依赖用户主动查看订单页；v2 接短信或站内信。**这会明显影响真实体验，但不影响演示。**

### 13.5 价格是单一价格，没有日历

节假日溢价、周末价、长住价都做不了。v2 需新增 `room_type_price_calendar`（房型 × 日期 × 价格）。

---

## 14. v2 待办（不在本期）

按"用户价值 / 成本"排序，不是按模块排：

| 顺序 | 能力 | 前置条件 |
|---|---|---|
| 1 | 退款与已支付订单取消 | `payment` 退款记录 + 状态机补边 + 库存回滚 |
| 2 | 价格日历（节假日溢价） | 新增价格表；价格计算从"房型价"改为"按日累加" |
| 3 | 通知（短信 / 站内信） | 服务商账号；模板管理 |
| 4 | 会员折扣 | 先定义"折扣"唯一计算点；再谈积分与优惠券叠加顺序 |
| 5 | 积分与优惠券 | 在会员折扣稳定后，一次只加一种，每加一种都要更新 I6 |
| 6 | 评论（一单一评 + 回复 + 举报） | 需要"已完成订单"种子数据支撑演示 |
| 7 | 点餐 | 依赖在住状态与商品库存条件更新 |
| 8 | 收藏 | **先修正设计：收藏对象应为酒店而非房型** |
| 9 | 保洁任务 | 明确它是"任务流转"而非排班，避免过度设计 |
| 10 | 实名认证 | 补审核入口与脱敏展示 |
| 11 | 员工数据范围（`user_hotel`） | 多酒店真正落地 |
| 12 | 操作日志与归档 | 表增长到 10 万行前必须做 |
| 13 | **AI 客房服务助手** | 见 14.1 |

### 14.1 AI 模块的前置设计（不先解决，做了也用不了）

| 问题 | 结论 |
|---|---|
| **会话如何绑定到房间** | 三选一按优先级：① 房间二维码（`room_id` + 一次性 token）② 前台代开并绑定 ③ 房号 + 手机号后四位校验。**不定这个，Agent 拿不到房间上下文** |
| 工具清单 | 7 个：查可用房、查订单、查房态、建保洁草稿、建点餐草稿、经营统计、查住客（脱敏） |
| 写操作 | 一律草稿 + 人工确认，Agent 无直接写权限 |
| 边界 | LLM 不算钱、不算库存、不算日期；不直连数据库 |
| 验收 | 单场景（客房服务）10 条人工用例通过；AI 不可用时业务不受影响 |
| 启动时机 | **订单域（M2 / M3）稳定之后再开始**，否则工具层要返工 |

---

## 15. 术语

| 术语 | 含义 |
|---|---|
| 间夜 | 一晚，`check_out − check_in` |
| 可售量 | 某房型某日 `total − booked` |
| 占用明细 | `order_room_hold`，一单占用的每一天 |
| 房态 | 房间此刻的**物理**状态，与是否被预订无关 |
| 营业日历 | `room_type_inventory`，按日展开的库存 |
| HITL | Human-in-the-loop，写操作需人工确认 |
| 契约 | OpenAPI 文档，前后端与 AI 的共同约定 |
