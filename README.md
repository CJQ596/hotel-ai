# 栖程酒店 · Qicheng Hotel

栖程酒店是一套前后端分离的酒店预订系统。住客可以按日期查房、下单和模拟支付，前台可以查询订单、登记同行住客、分房和办理退房。

[本地查房](http://127.0.0.1:5173/rooms) · [接口文档](http://127.0.0.1:8080/doc.html) · [架构与流程图](docs/architecture.md) · [OpenAPI 契约](docs/openapi.yaml)

![栖程酒店房型列表，展示入住日期、酒店筛选、每晚价格和可订间数](docs/rooms.png)

## 功能

| 使用者 | 可以做什么 |
|---|---|
| 游客 | 按酒店筛选、按价格排序，查看每晚余量。登录后返回原房型和日期 |
| 住客 | 预订 1 至 30 晚，查看本人订单，支付或取消待支付订单 |
| 前台 | 按订单号、状态或入住日期查找订单，登记 1 至 10 位住客，办理入住和退房 |

系统按房型和日期扣减库存，**入住时分配具体房号**。例如周五入住、周日退房，只占用周五和周六两晚。任何一晚满房，整笔预订都会回滚。

> 本项目用于本地开发和演示。验证码登录和支付均为模拟功能。前台能查看全部酒店的订单，暂未接入真实短信、收款、退款和分店权限隔离。

## 本地运行

准备 JDK 17、Maven 3.9、Node.js 22、MySQL 8 和 Redis。启动 MySQL 与 Redis 后，在仓库根目录打开 PowerShell。

| 服务 | 默认地址 | 说明 |
|---|---|---|
| MySQL | `localhost:3306` | 数据库 `hotel_db`，本地账号 `root` |
| Redis | `localhost:6379` | 逻辑库 0，本地无密码 |
| 后端 | `127.0.0.1:8080` | Spring Boot 3、MyBatis-Plus、JWT |
| 前端 | `127.0.0.1:5173` | Vue 3、TypeScript、Vite、Pinia、Element Plus |

### 1. 准备数据库

**已有 `hotel_db`** 时跳过建表。若已包含 `room_type_inventory` 和 `order_room_hold`，可以先做只读检查。

```powershell
mysql -h localhost -u root -p hotel_db -e "source docs/check-inventory.sql"
```

第一组结果列出超时待支付订单。后三组用于排查间夜明细、库存和房号冲突。缺表或发现差异时，按[升级与回退说明](docs/architecture.md#升级与回退)核对数据。

<details>
<summary><strong>首次安装</strong> · 仅在没有 hotel_db 时执行</summary>

```powershell
mysql -h localhost -u root -p -e "CREATE DATABASE hotel_db CHARACTER SET utf8mb4"
mysql --default-character-set=utf8mb4 -h localhost -u root -p hotel_db -e "source docs/hotel_db.sql"
```

[初始化脚本](docs/hotel_db.sql)创建 29 张表，写入 2 家酒店、3 个房型、5 间客房和基础角色。请勿在已有业务数据的库上重复执行。

</details>

### 2. 启动后端

```powershell
./scripts/setup-local.ps1
mvn -pl hotel-server spring-boot:run
```

[配置脚本](scripts/setup-local.ps1)首次运行时提示输入 MySQL 密码，并生成 `hotel-server/config/application-local.yml`。已有该文件时会保留原配置。需要手动配置时可参考[配置模板](hotel-server/src/main/resources/application-local.example.yml)。请保管好密钥，不要将本机配置提交到 Git。

**接入历史库前先检查定时任务。** 默认每分钟扫描一次，自动取消超过 30 分钟的待支付订单并归还库存。在启动后端的终端中设置 `$env:APP_JOBS_ENABLED='false'` 可暂停定时任务。暂停期间超时订单仍占库存，无法继续支付。核对后设置 `$env:APP_JOBS_ENABLED='true'` 并重启后端即可恢复。

启动成功后可打开 [Knife4j](http://127.0.0.1:8080/doc.html) 或查看[完整 OpenAPI 定义](http://127.0.0.1:8080/v3/api-docs)。

### 3. 启动前端

另开一个 PowerShell 终端，从仓库根目录执行。

```powershell
Set-Location hotel-frontend
npm.cmd ci
npm.cmd run dev -- --host 127.0.0.1
```

浏览器打开 [客房列表](http://127.0.0.1:5173/rooms)。首次导入演示数据后应看到 3 个房型。后续启动时，如依赖未变化，可跳过 `npm.cmd ci`。

## 体验预订和入住

1. 在房型详情选择「今天 1 晚」，点击「登录后预订」。这样当天就可以测试入住。
2. 输入测试手机号和演示验证码。首次登录会注册普通用户。[模板](hotel-server/src/main/resources/application-local.example.yml)中的默认验证码为 `123456`，实际值以本机 `app.auth.demo-code` 为准。
3. 提交预订后打开[我的订单](http://127.0.0.1:5173/orders)。可取消待支付订单，或完成模拟支付并记下订单号。
4. 换用具备 `order:manage` 权限的账号进入[前台管理](http://127.0.0.1:5173/admin/orders)。查找订单，用虚构的住客信息办理入住。确认房号后办理退房，房间将进入待清扫状态。

<details>
<summary>新建演示库如何配置前台账号？</summary>

演示库没有预设管理员。先用另一个测试手机号登录一次，再由数据库管理员在 `hotel_db` 中为该用户分配「前台操作员」角色。将下面的占位符替换为该测试手机号。

```sql
INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id
FROM user u
JOIN role r ON r.role_name = '前台操作员'
WHERE u.phone = '替换为已注册的前台手机号'
  AND u.is_deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM user_role ur
      WHERE ur.user_id = u.id AND ur.role_id = r.id
  );
```

退出并重新登录，导航栏会显示「前台管理」。请勿在公开环境开启固定验证码登录。

</details>

## 测试与构建

以下命令均在仓库根目录执行。

| 目标 | 命令 |
|---|---|
| 日期规则单元测试 | `mvn test` |
| 本地 MySQL 与 Redis 集成测试 | `./scripts/test-local.ps1` |
| 使用 Docker 运行全部后端测试并打包 | `mvn -pl hotel-server package '-Dtest=*Test,*IT'` |
| 前端类型检查与生产构建 | `npm.cmd --prefix hotel-frontend run build` |

[本地测试脚本](scripts/test-local.ps1)需要 MySQL 临时建库权限和专用 Redis 逻辑库 15。脚本创建随机命名的测试库，结束时仅删除当次创建的库。持续集成配置见 [GitHub Actions](.github/workflows/verify.yml)。

后端 JAR 输出到 `hotel-server/target/`，运行时从 `hotel-server/` 目录启动以加载外部配置。前端产物在 `hotel-frontend/dist/`。开发服务器将 `/gateway` 转发到后端并去掉此前缀，可用 `HOTEL_API` 修改转发目标。部署时配置等效代理或在构建前设置 `VITE_API_BASE_URL`，并让页面路由回退到 `index.html`。

## 代码与文档

| 入口 | 内容 |
|---|---|
| [hotel-frontend/src](hotel-frontend/src/) | 页面、路由、接口请求与登录状态 |
| [hotel-server/src](hotel-server/src/) | 后端业务、配置与自动化测试 |
| [开发指南](docs/architecture.md) | 架构、ER 图、状态机、交易流程、业务错误码和升级说明 |
| [接口契约](docs/openapi.yaml) | 预订和前台管理的 20 条接口路径 |
| [初始化 SQL](docs/hotel_db.sql) · [只读对账 SQL](docs/check-inventory.sql) | 空库建表、演示数据和库存核对 |
