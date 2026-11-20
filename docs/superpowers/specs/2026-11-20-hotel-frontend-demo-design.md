# IntelliHotel 前端演示（方案 A）设计文档

> 状态：待审批　日期：2026-11-20　范围：最小可用演示前端

## 1. 意图与为什么

给现有 Spring Boot 后端配一个能在浏览器里完整走通主链路的前端，用于**作品集 / 面试 / 课程演示**：

> 登录 → 浏览酒店与房型 → 选日期下单 → 模拟支付 → 在"我的订单"里看到状态变化
> 另加一个管理端订单页，演示"前台办理入住 / 退房"。

成功标准：演示者不碰 curl、不碰数据库，只用页面就能把上面这条链路走完，且每个按钮的反馈和后端真实行为一致。

## 2. 目标

- 5 个页面：登录、房型列表、房型详情+预订、我的订单、管理端订单
- 全部对接真实后端接口，不做 mock
- 登录态持久化（刷新页面不丢）
- 统一处理 `{code, message, data}` 返回体与错误提示
- 视觉上干净、可用，不追求动画与首页包装（方案 B 内容，后续可选）

## 3. 非目标 / 反目标

- **不做**按日期真实可用房（后端 `available/byDate` 是未实现筛选的占位接口）
- **不做**真实支付、退款、评论、点餐、积分、优惠券
- **不做**权限管理 UI、用户注册页（验证码登录即自动注册）
- **不做** SSR、i18n、移动端专项适配（保持基本响应式即可）
- 反目标：为了"看起来完整"而伪造后端没有的数据或功能

## 4. 约束（来自现有后端）

| 项 | 现状 |
|---|---|
| 返回体 | HTTP 恒为 200，业务码在 body：`code` 200/400/401/40101/403/404/409 |
| 鉴权 | `Authorization: Bearer <accessToken>`；access 30 分钟，refresh 7 天 |
| 登录 | `POST /api/user/login?phone=&code=`，演示验证码固定 `123456`，用户不存在自动注册 |
| 管理员 | 管理端接口需要 `user_role → role_permission`；演示账号 `13800001111` 已有管理员角色 |
| CORS | 后端已允许 `http://localhost:5173`、`127.0.0.1:5173`、`3000` |
| 库存 | 现有模型是"房型一个 Redis 计数器"，不是按日期；演示只走单次下单 |
| 图片 | `room_type.cover_image`、`hotel.cover_image` 可能为空，必须兜底 |
| 分页 | `GET /user/order/page` 返回 MyBatis-Plus `Page`：`records/total/current/size` |
| 管理端分页 | `GET /admin/roomOrder/page` 返回 `Page<RoomOrder>`（原始实体，无 `typeName`） |

## 5. 做法对比（已选 A）

- **A. 最小可用演示（选中）**：真实接口、5 页、Element Plus 轻定制。最快得到可演示链路。
- B. 作品集增强：A + 首页视觉、动效、自定义主题。多 1–2 周，后续可在 A 上增量做。
- C. 视觉原型优先：先静态页再对接，返工一次，不划算。

选择 A 的原因：当前瓶颈是"没有可点的链路"，不是视觉；A 完成后所有 B 的增强都不需要推翻结构。

## 6. 技术方案

### 6.1 位置与栈

```
hotel-frontend/                 # 仓库根目录，独立 npm 项目
├── index.html
├── package.json
├── vite.config.ts
├── tsconfig.json
├── .env.development            # VITE_API_BASE_URL=http://localhost:8080
└── src/
    ├── main.ts
    ├── App.vue
    ├── router/index.ts
    ├── stores/auth.ts
    ├── api/                    # http.ts + auth/room/order/admin
    ├── types/                  # 手写后端 VO 类型
    ├── views/                  # 5 个页面
    ├── components/             # RoomCard、StatusTag、ImageFallback
    ├── utils/format.ts         # 金额、日期、状态映射
    └── styles/                 # 变量与全局样式
```

- Vue 3（`<script setup>` + TS）、Vite 5、Vue Router 4、Pinia、Element Plus、axios、dayjs
- 包管理用 **npm**（本机 Node 22 / npm 10 已验证）
- 不引入 OpenAPI 生成器，类型手写，保持简单

### 6.2 运行与接口地址

- 开发：`npm run dev` → `http://localhost:5173`（后端 CORS 已放行）
- axios `baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'`
- 生产构建：`npm run build`，产物用于静态托管（本期不部署）

### 6.3 路由

| 路径 | 页面 | 访问控制 |
|---|---|---|
| `/login` | 登录 | 公开 |
| `/rooms` | 房型列表 | 需登录 |
| `/rooms/:id` | 房型详情 + 预订 | 需登录 |
| `/orders` | 我的订单 | 需登录 |
| `/admin/orders` | 管理端订单 | 需登录；接口返回 403 时页面显示"无权限" |
| `/` | 重定向到 `/rooms` | — |

未登录访问受保护路由 → 跳 `/login?redirect=...`。

### 6.4 登录态

- Pinia `auth` store：`accessToken`、`refreshToken`、`user`，持久化到 `localStorage`
- axios 请求拦截器附加 Bearer token
- 响应拦截器：
  - `code === 200` → 返回 `data`
  - `code === 401 || code === 40101` → 清空登录态，跳登录页
  - 其他 → `ElMessage.error(message)` 并 reject
- 本期不做自动刷新 token；30 分钟过期后由用户重新登录（演示足够）

### 6.5 接口封装

| 方法 | 用途 |
|---|---|
| `login(phone, code)` | `POST /api/user/login` |
| `getHotel()` | `GET /user/hotel` |
| `getRoomTypes(params)` | `GET /user/roomType/list?rentType=&sort=` |
| `getRoomTypeDetail(id)` | `GET /user/roomType/detail/{id}` |
| `createOrder(dto)` | `POST /user/order/create` |
| `getMyOrders(params)` | `GET /user/order/page?pageNum=&pageSize=&orderStatus=` |
| `getOrderDetail(id)` | `GET /user/order/detail/{id}` |
| `payOrder(id)` / `cancelOrder(id)` | `POST /user/order/pay/{id}` / `cancel` |
| `logout()` | `POST /api/logout`（尽力而为，失败也清本地） |
| `getAdminOrders(params)` | `GET /admin/roomOrder/page?pageNum=&pageSize=&status=&orderNo=` |
| `adminCheckIn/Finish/Cancel(id)` | `POST /admin/roomOrder/{checkIn|finish|cancel}/{id}` |

### 6.6 页面行为

**登录页**
- 手机号 + 验证码输入；提示"演示验证码 123456"
- 快捷按钮："管理员演示账号 13800001111"、"随机新用户"
- 成功后跳 `redirect` 或 `/rooms`

**房型列表**
- 顶部酒店信息（名称/地址/电话/星级），无图时渐变占位
- 筛选：出租类型、价格排序（升/降）
- 卡片：封面（无图用渐变色 + 房型名首字）、房型名、酒店名、价格/晚、面积、床数、可订数量
- 点击卡片 → 详情

**房型详情 + 预订**
- 图区（占位兜底）、名称、价格、面积、床数、介绍、空闲房间号
- 日期选择：入住 / 退房（`checkOut > checkIn`，最多 30 晚），实时显示间夜数与总价（房价 × 间夜）
- "立即预订"：创建订单成功后提示并跳转 `/orders`，新订单为"待支付"
- 明确提示：可售数量来自现有库存计数模型，仅演示用途

**我的订单**
- 状态筛选 Tab：全部 / 待支付 / 已支付 / 入住中 / 已完成 / 已取消
- 分页列表：订单号、房型、酒店、日期、间夜、金额、状态标签、下单时间
- 操作：
  - 待支付：支付、取消
  - 已支付待确认：查看详情（无取消入口，符合后端规则）
  - 其他：查看详情
- 支付 / 取消成功后刷新列表；失败按后端 message 提示（如 409）
- 详情抽屉：订单信息、酒店名、支付流水、入住人信息（有则显示）

**管理端订单**
- 仅管理员可用；权限不足时显示空态与"当前账号无管理员权限"
- 表格：订单号、手机号、房型ID、入住/退房、间夜、金额、状态、创建时间
- 筛选：订单号、状态；分页
- 操作：办理入住（状态 2）、退房（状态 4）、取消（非终态）
- 不提供新建/编辑订单

### 6.7 视觉与交互约定

- Element Plus 默认组件 + 一套主题色 CSS 变量（深蓝 + 米白），不引第三方模板
- 金额统一 `¥xx.xx`；日期 `YYYY-MM-DD`；时间 `YYYY-MM-DD HH:mm`
- 列表加载用 `v-loading`；空态用 `el-empty`；错误用 `ElMessage`
- 图片组件 `ImageFallback`：加载失败/为空时显示渐变占位

### 6.8 状态映射

`1 待支付 / 2 已支付待确认 / 3 已确认 / 4 入住中 / 5 已完成 / 6 已取消 / 7 已退款`，颜色分别为 warning/primary/info/success/success/info/danger。

## 7. 演示前置数据

- 后端本地启动（`mvn -pl hotel-server spring-boot:run`），MySQL/Redis 已运行
- 演示账号 `13800001111`（管理员）已存在并授予 `user_role=1`；其他任意手机号自动注册为普通用户
- 酒店 2 家、房型 3 个、房间 5 间为现有种子数据，封面可能为空

## 8. 验证方式

1. `npm run build` 通过
2. 浏览器（可用 Playwright）走通：登录 → 列表 → 详情 → 下单 → 支付 → 订单状态变化
3. 越权/异常：支付后取消返回 409 并正确提示；普通用户访问管理端显示无权限
4. 刷新页面登录态保持；退出后回到登录页

## 9. 风险与已知限制

- 库存不是按日期模型：不同日期分别下单可能误判可售，演示话术需回避
- `/available/byDate` 占位：详情页不展示"该日期剩余具体房间"
- 管理端返回原始实体，房型名称需前端按 `roomTypeId` 额外查（或先显示 ID；列为可选项）
- access token 30 分钟过期，长演示中途可能需要重新登录

## 10. 留给实施者的决定

- 组件拆分粒度与文件名
- 是否在管理端补充房型名称查询（可复用 list 接口做 id→name 映射）
- 主题色具体色值与排版细节
- 是否加入极简首页（默认不加）
