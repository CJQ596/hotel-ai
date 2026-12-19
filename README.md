# 栖程酒店 · Qicheng Hotel

Vue 3 与 Spring Boot 3 前后端分离的酒店预订项目。游客按日期查房，住客下单和模拟支付，前台登记同行住客、分配房号并办理退房。项目保留原仓库地址和 Maven 坐标。

![栖程酒店客房列表，使用演示数据](docs/rooms.png)

## 先看设计

| 文档 | 用途 |
|---|---|
| [重构方案](docs/REFACTOR.md) | 目录、依赖、组件图、ER 图、状态机、交易流程和回退 |
| [需求与验收](docs/PRD.md) | 当前功能边界、行为与测试 |
| [接口契约](docs/openapi.yaml) | 预订及前台的 20 条 OpenAPI 路径 |
| [空库初始化](docs/hotel_db.sql) · [只读对账](docs/check-inventory.sql) | 29 张表与演示房型、占用和房态检查 |
| [变更与已知限制](docs/重构评估与路线图.md) | 升级注意事项和后续工作 |

## 本机启动

使用 JDK 17、Maven 3.9、Node.js 22、MySQL 8、Redis。以下 PowerShell 命令从仓库根目录运行。默认连接 localhost:3306/hotel_db 和 localhost:6379 的逻辑库 0。Redis 本地无需密码。数据库用户名默认为 root。

### 1. 检查数据库

已有按日库存表的库直接执行只读检查。先检查第一组超时订单，再决定是否启动定时任务。其他结果集应为空。

```powershell
mysql -h localhost -u root -p hotel_db -e "source docs/check-inventory.sql"
```

仅全新环境需要创建空库并导入一次。脚本要求调用者选库，不含 DROP 和 USE。旧版缺表时先备份并在副本上迁移。

```powershell
mysql -h localhost -u root -p -e "CREATE DATABASE hotel_db CHARACTER SET utf8mb4"
mysql --default-character-set=utf8mb4 -h localhost -u root -p hotel_db -e "source docs/hotel_db.sql"
```

### 2. 启动后端

```powershell
./scripts/setup-local.ps1
mvn -pl hotel-server spring-boot:run
```

首次运行脚本会提示输入 MySQL 密码并生成本地密钥，已有 hotel-server/config/application-local.yml 时保持原样。旧项目升级要沿用原 JWT、AES 密钥和 IV。将原资源目录的本机配置复制到 hotel-server/config/，参照 [模板](hotel-server/src/main/resources/application-local.example.yml) 补充 server.address 和 app 配置。不要将真实凭据提交到 Git。

启动时使用 hotel-server 作为工作目录。后端为 [127.0.0.1:8080](http://127.0.0.1:8080/doc.html)，可以查看 [完整 API 定义](http://127.0.0.1:8080/v3/api-docs)。运行 JAR 时也要从 hotel-server 目录启动，以加载外部 config 目录。

默认每分钟扫描未支付订单。检查历史库时可在启动前设置 `$env:APP_JOBS_ENABLED='false'` 暂停所有定时任务。确认历史数据后设置 `$env:APP_JOBS_ENABLED='true'` 并重新启动。任务暂停期间到期订单无法支付，仍会占用库存，需手动取消或恢复任务。

### 3. 启动网页

在另一个终端运行以下命令。

```powershell
Set-Location hotel-frontend
npm.cmd ci
npm.cmd run dev -- --host 127.0.0.1
```

打开 [栖程酒店](http://127.0.0.1:5173/rooms)。本地 Vite 将 /gateway 转发至 127.0.0.1:8080。可用 HOTEL_API 指定开发代理目标。部署 dist 时配置同样的反向代理并移除 /gateway 前缀，或在构建时设置 VITE_API_BASE_URL。Vue Router 使用 history 模式，页面路由需回退至 index.html。

## 走一遍预订流程

1. 列表选择酒店和日期，进入房型详情。当天演示入住可使用「今天 1 晚」。
2. 点击「登录后预订」。输入演示手机号和本地 app.auth.demo-code。模板默认验证码为 `123456`，首次登录自动注册。使用虚构测试数据。仅在本机演示时开启 app.demo.enabled。
3. 登录会返回原日期。点击「立即预订」，到我的订单查看应付金额。可取消待支付单，或点击支付并确认模拟支付。支付成功后显示待入住。
4. 使用具备 order:manage 的账号登录前台管理。全新演示库没有默认管理员。先用另一个测试手机号登录，确认本人账号，再由数据库管理者执行以下 SQL。仅限空库种子角色，替换手机号后运行。

```sql
INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM user u JOIN role r ON r.role_name = '前台操作员'
WHERE u.phone = '替换为已注册的前台手机号' AND u.is_deleted = 0
  AND NOT EXISTS (SELECT 1 FROM user_role ur WHERE ur.user_id = u.id AND ur.role_id = r.id);
```

5. 重新登录前台账号。打开订单，登记 1 至 10 位住客，确认入住后查看酒店及房号。办理退房后房间进入待清扫。已有保洁任务完成或管理员核实清扫完成后恢复空闲。前台账号的订单权限覆盖全部酒店。

## 测试与交付

```powershell
# 不依赖外部服务的单元测试
mvn test
# 需要 MySQL root 临时建库权限和专用 Redis 逻辑库 15
./scripts/test-local.ps1
# 另一种方式，使用 Docker 的临时 MySQL 和 Redis
mvn -pl hotel-server package '-Dtest=*Test,*IT'
# 前端类型检查与打包
npm.cmd --prefix hotel-frontend run build
```

本地脚本只删除当次创建的随机测试库，Redis 测试使用独立逻辑库，不执行清库。GitHub Actions 在功能分支推送和面向 master 的拉取请求上执行容器测试及网页构建。完整验证范围见 [验收记录](docs/PRD.md)。

项目供本地开发演示。短信、真实收款、已支付退款和跨店数据隔离均未接入。演示登录与模拟支付默认依赖显式配置，不能将演示环境公开部署。
