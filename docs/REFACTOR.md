# 栖程酒店 · 重构设计

## 01 目录与依赖

```text
hotel-refactor/
├── pom.xml                                Maven 聚合及版本管理
├── hotel-server/
│   ├── src/main/java/com/hotel/system/
│   │   ├── controller/ dto/ vo/           HTTP 边界
│   │   ├── booking/                       入离日期、库存占用与订单流转规则
│   │   ├── service/impl/                  业务编排、事务入口
│   │   ├── mapper/ entity/                MyBatis-Plus 数据映射
│   │   └── config/ interceptor/ task/     配置、鉴权、调度
│   ├── src/main/resources/                分环境配置
│   └── src/test/                          单元和数据库集成测试
├── hotel-frontend/src/
│   ├── api/ stores/ router/ types/         请求、会话、路由与接口类型
│   └── views/ components/ utils/ styles/  页面、复用组件和校验
├── scripts/                               本机检查和可重复联调
├── docs/                                  设计、SQL、验收依据
└── .github/workflows/                      持续集成
```

| 层 | 依赖与版本基线 | 作用 |
|---|---|---|
| 服务端 | Java 17、Maven 3.9、Spring Boot 3.3.5、Web、Security、AOP | 保持现有单体部署及 REST 路由 |
| 数据 | MyBatis-Plus 3.5.9、JSQLParser、Connector/J、MySQL 8 InnoDB | 分页、行锁与事务 |
| 会话 | Spring Data Redis、Redis、JJWT 0.11.5 | 令牌轮换与注销。Redisson 3.23.5 仅供已有扩展功能 |
| 其他 | Knife4j 4.5.0、Lombok、OSS 3.15.0（可选存储）、Fastjson 1.2.83（遗留） | 沿用现有依赖，集中在父 POM 管理 |
| 网页 | Node 22、Vue 3.5、Router 4、Pinia 2、Element Plus 2、Axios 1、Day.js 1 | 按 package-lock.json 安装 |
| 验收 | TypeScript 5.6、Vite 5、vue-tsc、JUnit 5、Spring Boot Test、Testcontainers | 类型检查、构建、真实 MySQL 和 Redis 并发回归 |

## 02 需求、风险与取舍

以 97ada71 和本地待提交的按日库存改动为起点。保留单仓双端、29 张业务表和已有扩展接口。既有订单和会员权益需要兼容。业务暂不接入真实短信、资金结算、退款、AI 和跨店权限隔离。

| 角色 | 可执行场景 | 验收条件 |
|---|---|---|
| 游客 | 查酒店、按日期比较房型与逐日余量 | 可免登录浏览，提交预订前登录，日期不丢失 |
| 住客 | 创建、查看、模拟支付或取消本人的订单 | 越权返回业务码 404，失效会话不能写入 |
| 前台 | 筛选订单、入住分房、办理退房 | 需要 order:manage，重复办理返回 409，同一房间不能同时分给两单 |
| 调度 | 关闭超过 30 分钟的待付单 | 单笔失败整笔回滚，不阻塞其他订单 |

原有风险包括列表无限制地展开日期、查询逐房型写库、支付提前占用物理房间、管理端绕过状态机写订单、定时取消缺少独立事务、两种令牌用途混用。以预订主流程为改造边界，点餐、评论和保洁等沿用现有业务。历史路线图与本设计冲突时以本文为准。

## 03 系统与数据

```mermaid
flowchart LR
    V[Vue 浏览器] -->|HTTP JSON| W[Spring MVC]
    W --> A[身份与权限拦截器]
    A --> S[订单和库存服务]
    A --> R[(Redis 会话)]
    S --> M[(MySQL 订单与日库存)]
    T[超时扫描] --> S
    S --> R
```

```mermaid
erDiagram
    HOTEL ||--o{ ROOM_TYPE : offers
    ROOM_TYPE ||--o{ ROOM : contains
    ROOM_TYPE ||--o{ ROOM_TYPE_INVENTORY : capacity
    USER ||--o{ ROOM_ORDER : places
    ROOM_TYPE ||--o{ ROOM_ORDER : reserved
    ROOM o|--o{ ROOM_ORDER : assigned
    ROOM_ORDER ||--o{ ORDER_ROOM_HOLD : nights
    ROOM_ORDER ||--o{ PAYMENT : attempts
    ROOM_ORDER ||--o{ HOTEL_CUSTOMER : guests
```

库存唯一键为房型和营业日，占用唯一键为订单号和营业日，支付流水号唯一。日期按上海时间，区间含入住日、不含离店日，1 至 30 晚，最远退房日为今天加 90 天。查询缺行按非维修房数计算，写入时补齐库存。列表和详情都按逐晚可售最小值显示。提交时仍要复核余量。

## 04 交易流程与契约

```mermaid
flowchart TD
    A[校验身份、日期、房型和房价] --> B[事务内升序占用每个间夜]
    B --> C{全部成功}
    C -->|否| D[回滚并返回冲突日期]
    C -->|是| E[写订单、占用明细与待支付流水]
    E --> F[提交]
    F --> G{待支付状态条件更新}
    G -->|取消或超时| H[同一事务逐日归还并删除明细]
    G -->|模拟支付| I[记账并保留订单价格]
    G -->|状态已变化| J[拒绝重复操作]
    I --> K[到店锁定空房并登记住客]
    K --> L[退房并更新房态]
```

```mermaid
stateDiagram-v2
    [*] --> Pending
    Pending --> Cancelled: 主动取消或超时
    Pending --> Paid: 模拟支付
    Paid --> Staying: 到店分房
    Staying --> Finished: 退房
    Cancelled --> [*]
    Finished --> [*]
```

| 请求 | 主要输入与约束 |
|---|---|
| POST /api/user/login、/api/token/refresh、/api/logout | 手机号与演示验证码、单次刷新令牌、注销当前会话 |
| GET /user/roomType/list、/detail/{id}、/availability | checkIn、checkOut 使用 YYYY-MM-DD，余量接口另传 roomTypeId |
| POST /user/order/create | JSON 含 roomTypeId、checkIn、checkOut，返回订单号 |
| GET /user/order/page、/detail/{id} | 本人分页和详情 |
| POST /user/order/pay/{id}、/cancel/{id} | 仅待付，可重复请求但只生效一次 |
| GET /admin/roomOrder/page | pageNum、pageSize、status、orderNo、checkInStart、checkInEnd |
| POST /admin/roomOrder/checkIn/{id}、/finish/{id} | 订单状态 2 或旧 3 → 4 → 5 |

沿用 code、message、data 响应体。200 成功，400 参数错误，401 或 40101 未登录或令牌失效，403 缺权限，404 无可见记录，409 库存或订单状态冲突。浏览器依据业务码处理，接口明细见运行时 /doc.html。

## 05 实施、验收与回退

1. 从 master 建立 codex/hotel-refactor 工作树。先交付设计，再分提交接入本地后端、库存测试和 Vue 页面。保留原始工作区及暂存区。
2. 复用已有结构，分离空库初始化和日常启动。检查本机连接，独立测试库运行断言，禁止向 hotel_db 导入重置脚本。
3. 统一日期校验及批量余量读取。核对 200 并发抢 10 间、跨夜部分失败回滚、精确释放、到店分房和支付冲突。
4. 收敛登录权限和角色入口，联调游客、住客与前台界面，检查异常提示、浏览器刷新和退出。
5. Maven 测试、前端生产构建、浏览器验收、敏感信息与 Git 差异检查。推送功能分支，保留 master 供评审。
6. 上线前备份数据。回退优先撤回对应提交并同时回退两端。旧版按房号锁房与新版按日库存不兼容，已有新订单时先停止接单、核对逐日占用与流水，再决定是否恢复快照，禁止直接覆盖现库。
