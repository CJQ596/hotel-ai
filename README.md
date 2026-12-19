# 栖程酒店 · Qicheng Hotel

栖程把一次入住拆成三份工作。住客在手机或电脑上订房，前台登记入住、退房并派工，保洁员用手机完成清扫。三个 Vue 应用独立构建，共用 Spring Boot 服务和同一套房态。

[三端设计与流程图](docs/portals.md) · [库存、鉴权与数据模型](docs/architecture.md) · [本地接口文档](http://127.0.0.1:8080/doc.html)

| 入口 | 主要操作 |
|---|---|
| [用户端](http://127.0.0.1:5173/rooms) | 按门店和日期查房，收藏、预订、积分支付、取消或模拟退款，在住点餐，离店评价，修改昵称、查看积分和兑换券 |
| [管理端](http://127.0.0.1:5174/) | 查看经营概览和房量，办理入住退房，管理酒店、房型和房间，派工、处理异常、配送餐单、回复评价、查看会员、分配角色和查询日志 |
| [保洁端](http://127.0.0.1:5175/tasks) | 查看本人任务，开始清扫，上报异常，确认完成，查看完成记录 |

![栖程酒店用户端查房](docs/rooms.png)

<details>
<summary>查看管理端和保洁端实测截图</summary>

![管理端的经营概览与未来七天待入住订单](docs/admin.png)

<img src="docs/cleaner.png" width="360" alt="保洁端按酒店和楼层区分两间 1001 号房">

</details>

系统按房型和日期扣减库存，**入住时分配具体房号**。周五入住、周日退房，只占用周五和周六两晚。退房会同时生成清扫任务，保洁完成后房间才恢复空闲。

> 适合本地开发和演示。验证码、支付和退款均为模拟功能。优惠券支持兑换及展示，尚未接入订单核销。员工权限按功能划分，未做分店数据隔离。请勿对外开放演示登录或录入真实住客证件。

## 本地运行

准备 JDK 17、Maven 3.9、Node.js 22、MySQL 8 和 Redis。启动 MySQL 与 Redis 后，在仓库根目录打开 PowerShell。

| 服务 | 默认地址 | 说明 |
|---|---|---|
| MySQL | `localhost:3306` | 数据库 `hotel_db`，本地账号 `root` |
| Redis | `localhost:6379` | 逻辑库 0，本地无密码 |
| 后端 | `127.0.0.1:8080` | Spring Boot 3、MyBatis-Plus、JWT |
| 三个前端 | `127.0.0.1:5173 / 5174 / 5175` | Vue 3、TypeScript、Vite、Pinia、Element Plus |

### 1. 准备数据库

**已有 `hotel_db`** 时跳过建表。若已包含 `room_type_inventory` 和 `order_room_hold`，可以先做只读检查。

```powershell
mysql -h localhost -u root -p hotel_db -e "source docs/check-inventory.sql"
```

第一组结果列出超时待支付订单。后三组用于排查间夜明细、库存和房号冲突。缺表或发现差异时，按[升级与回退说明](docs/architecture.md#升级与回退)核对数据。

从原预订版本升级时，先备份并检查餐单关联字段。

~~~powershell
mysql -h localhost -u root -p hotel_db -e "SHOW COLUMNS FROM food_order LIKE 'room_order_id'"
~~~

若表存在且查询为空，执行一次增量脚本。该列允许为空，保留原餐单。全新建库已包含该字段。

~~~powershell
mysql --default-character-set=utf8mb4 -h localhost -u root -p hotel_db -e "source docs/upgrade-portals.sql"
~~~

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

### 3. 启动三个前端

在仓库根目录执行一次 `npm.cmd ci`。如遇镜像问题，可用 `npm.cmd ci --replace-registry-host=always --registry=https://registry.npmjs.org/`。运行 `npm.cmd run dev:all` 可在同一终端启动三个站点。需要单独调试时，按下表只启动对应站点。

| 入口 | 命令 | 登录条件 |
|---|---|---|
| 用户端 | `npm.cmd run dev:web` | 游客可查房，手机号首次登录注册 |
| 管理端 | `npm.cmd run dev:admin` | 至少拥有一个管理页面对应的权限 |
| 保洁端 | `npm.cmd run dev:cleaner` | 具备 `clean:task:my` 权限 |

## 本地演示

新库不预置管理员。用不同的虚构手机号分别登录一次用户端，生成住客、管理员和保洁员账号。验证码以本机 `app.auth.demo-code` 为准，模板默认 `123456`。首次授权由数据库管理员在演示库执行下面的 SQL，先替换管理员手机号。

```sql
INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM user u
JOIN role r ON r.role_name = '超级管理员'
WHERE u.phone = '替换为已注册的管理员手机号' AND u.is_deleted = 0
  AND NOT EXISTS (SELECT 1 FROM user_role ur WHERE ur.user_id = u.id AND ur.role_id = r.id);
```

1. 管理员在管理端进入「账号管理」，查找另一个账号并分配「保洁人员」。按需为其他账号分配「前台操作员」。员工角色变更后重新登录刷新菜单。
2. 住客在房型详情选择「今天 1 晚」，提交预订，打开「我的订单」支付。仅待支付订单可取消，未入住的模拟支付单可退款。已用掉赠分且余额不足时需要人工处理。
3. 前台在「前台订单」中用虚构资料办理入住。管理员可在「餐品管理」新增餐品，住客从在住订单点餐并支付，前台在「送餐订单」接单和确认送达。
4. 退房后在「保洁调度」按酒店和房号找到新任务并派工。住客可发布评价。
5. 保洁员在「我的工作」刷新任务、开始清扫。遇到问题可上报异常，管理员核实后重派。清扫完成后在「实时房态」确认房间恢复空闲。

## 测试与构建

以下命令均在仓库根目录执行。

| 目标 | 命令 |
|---|---|
| 日期规则单元测试 | `mvn test` |
| 本地 MySQL 与 Redis 集成测试 | `./scripts/test-local.ps1` |
| 使用 Docker 运行全部后端测试并打包 | `mvn -pl hotel-server package '-Dtest=*Test,*IT'` |
| 前端类型检查与生产构建 | `npm.cmd run build` |

[本地测试脚本](scripts/test-local.ps1)需要 MySQL 临时建库权限和专用 Redis 逻辑库 15。脚本创建随机命名的测试库，结束时仅删除当次创建的库。持续集成配置见 [GitHub Actions](.github/workflows/verify.yml)。

后端 JAR 输出到 `hotel-server/target/`，运行时从 `hotel-server/` 目录启动以加载外部配置。前端产物分别位于三个站点的 `dist/` 目录。开发服务器将 `/gateway` 转发到后端并去掉此前缀，可用 `HOTEL_API` 修改转发目标。部署时配置等效代理或在构建前设置 `VITE_API_BASE_URL`，并让页面路由回退到 `index.html`。

## 代码与文档

| 入口 | 内容 |
|---|---|
| [用户端](hotel-web/src/) · [管理端](hotel-admin/src/) · [保洁端](hotel-cleaner/src/) | 各站点页面和路由 |
| [共享前端](packages/shared/src/) | 请求、登录、状态和类型 |
| [三端设计](docs/portals.md) | 项目目录、依赖、权限、任务流程与验收 |
| [hotel-server/src](hotel-server/src/) | 后端业务、配置与自动化测试 |
| [开发指南](docs/architecture.md) | 架构、ER 图、状态机、交易流程、业务错误码和升级说明 |
| [接口契约](docs/openapi.yaml) | 47 条核心接口路径，完整接口见运行中服务的 /v3/api-docs |
| [初始化 SQL](docs/hotel_db.sql) · [只读对账 SQL](docs/check-inventory.sql) | 空库建表、演示数据和库存核对 |
