# 酒店预订系统 · 库存一致性改造与 AI 服务集成

> 一个基于 Spring Boot 3 的酒店预订系统后端。当前处于**重构准备阶段**：
> 已完成后端死代码清理与问题盘点，核心改造（按日库存模型、鉴权收敛、统一错误模型）尚未开始。

---

## 当前状态

| 模块 | 状态 |
|------|------|
| `hotel-server`（Spring Boot 后端） | ✅ 可编译（`mvn compile` 通过，208 class）、27 个 Controller / 111 个接口；启动需 MySQL + Redis |
| `hotel-frontend`（Vue 前端） | ❌ 未开始 |
| `services/ai`（Python AI 服务） | ❌ 未开始 |
| 单元测试 | ❌ 无 |
| 版本控制 | ⚠️ 尚未 `git init` |

**已知缺陷与修复计划见 [docs/重构评估与路线图.md](docs/重构评估与路线图.md)** —— 该文档包含 16 项问题的证据、目标架构与四阶段路线图。在读完它之前，请勿把本项目当作可上线系统。

---

## 技术栈

- Java 17 / Spring Boot 3.3.5
- MyBatis-Plus 3.5.9 / MySQL 8
- Redis + Redisson（缓存、分布式锁）
- JWT（jjwt 0.11.5，双 Token）
- Knife4j（OpenAPI 3 文档）
- 阿里云 OSS（文件存储，支持本地存储降级）

---

## 目录结构

```
.
├── pom.xml                     # 父 POM
├── hotel-server/               # 后端服务
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/hotel/system/
│       │   ├── annotation/     # @RequiresPerm、@LogRecord
│       │   ├── aspect/         # 操作日志 AOP
│       │   ├── common/         # 统一返回体 R、分页参数
│       │   ├── config/         # Security / Redis / Redisson / Knife4j / Web
│       │   ├── controller/     # 27 个 Controller（用户端 /admin /cleaner）
│       │   ├── dto/ entity/ enums/ mapper/
│       │   ├── interceptor/    # JWT 认证、权限校验、全局异常
│       │   ├── service/impl/   # 业务实现
│       │   ├── task/           # 定时任务、异步日志消费
│       │   ├── util/           # RedisUtil / LockUtil / JwtUtil / AesUtil
│       │   └── vo/
│       └── resources/application.yaml
└── docs/                       # 设计文档、接口文档、测试文档
```

---

## 快速开始

前置：JDK 17、Maven 3.9+、MySQL 8、Redis 6+。

```bash
# 1. 建库并导入表结构（注意：SQL 里注释写的是 hotel_system，实际配置连的是 hotel_db）
mysql -uroot -p -e "CREATE DATABASE hotel_db DEFAULT CHARSET utf8mb4;"
mysql -uroot -p hotel_db < docs/hotel_db.sql

# 2. 复制 application-local.example.yml 为 application-local.yml 并填写密钥
#    （application-local.yml 已被 .gitignore 忽略，不会提交）
cp hotel-server/src/main/resources/application-local.example.yml \
   hotel-server/src/main/resources/application-local.yml

# 3. 编译并启动
mvn -DskipTests compile
mvn spring-boot:run -pl hotel-server
```

启动后接口文档：<http://localhost:8080/doc.html>

---

## 文档索引

| 文档 | 内容 |
|------|------|
| [PRD · 需求规格](docs/PRD.md) | **先读这个**：v1 范围（6 模块 / 30 条需求）、ER 图、状态机、时序图、不变量、可执行验收标准、v2 待办 |
| [重构评估与路线图](docs/重构评估与路线图.md) | 现状诊断：16 项问题及证据、目标架构、多 Agent 方案、四阶段路线图 |
| [数据库定义](docs/hotel_db.sql) | 29 张表 / 40 外键 / 索引 / 种子数据（含按日库存模型） |
| [学习文档](docs/学习文档.md) | **现状实现**说明：技术栈、包结构、各模块实现与踩坑记录（随重构逐步过时） |
| [Redis 使用文档](docs/Redis使用文档.md) | RedisUtil / LockUtil 用法、Key 规范、看门狗原理、锁与事务边界 |

> 关系说明：PRD 描述**要建成什么样**；重构评估描述**现在哪里不对**；学习文档描述**现在的代码怎么写的**。
> 旧的手工 curl 测试文档与接口文档已移除 —— 接口契约将以 `openapi.yaml` 重新建立。

---

## 业务范围

酒店/房型/房间管理 · 房间预订与支付 · 入住登记 · 线上点餐 · 会员积分与优惠券 ·
评论/回复/点赞/举报 · 收藏与标签 · 保洁任务状态机 · RBAC 权限 · 操作日志 · 实名认证

数据模型共 **29 张表**；现状代码提供 **111 个 HTTP 接口**（契约将按 PRD 重新定义）。

