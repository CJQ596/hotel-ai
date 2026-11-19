-- ============================================================================
--  IntelliHotel · 酒店预订系统 —— 数据库定义
--  版本 3.0 / 2026-11-19 · utf8mb4 · InnoDB · Asia/Shanghai
-- ============================================================================
--
--  【定位】
--  这是「按正确性设计」的目标 schema，不是旧代码的兼容补丁。
--  旧版（与当前后端匹配）保留在 docs/hotel_db.legacy.sql。
--
--  【落地前必须同步修改的后端代码】—— 不改这三处，应用启动即报 Unknown column
--    1. entity/User.java                 删除 role 字段（列已移除，权限统一走 RBAC）
--    2. JwtUtil / PermissionInterceptor  移除 role 相关签发与"管理员短路"判断
--    3. entity/FoodOrder.java            delivery_time → estimateMinutes
--  另外 entity 里用到 is_deleted 的类需要 @TableLogic 才能让全局逻辑删除生效。
--
--  【设计原则】
--    · 物理状态与库存状态分离：room.status 只表示房间此刻的物理状态，
--      可售量由 room_type_inventory 按日表达，占用由 order_room_hold 按日表达
--    · 配额扣减靠 DB 条件更新（booked < total），不依赖分布式锁
--    · 金额一律 DECIMAL，禁止浮点
--    · 删除统一用 is_deleted；status 只承载业务状态
--    · 业务主键（order_no）保持唯一并作为跨表引用键
--
--  ⚠️ 本脚本含 DROP TABLE，仅用于初始化/重置，重复执行会清空数据。
-- ============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET TIME_ZONE = '+08:00';

CREATE DATABASE IF NOT EXISTS `hotel_db`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;
USE `hotel_db`;


-- ============================================================================
-- 1. 酒店
-- ============================================================================
DROP TABLE IF EXISTS `hotel`;
CREATE TABLE `hotel` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `name`        varchar(100) NOT NULL COMMENT '酒店名称',
  `address`     varchar(255) NOT NULL COMMENT '地址',
  `phone`       varchar(20)  NOT NULL COMMENT '酒店电话',
  `cover_image` varchar(255) DEFAULT NULL,
  `intro`       text         COMMENT '简介',
  `star`        varchar(20)  DEFAULT NULL COMMENT '星级描述',
  `status`      tinyint      NOT NULL DEFAULT 1 COMMENT '1营业 0停业',
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`  tinyint      NOT NULL DEFAULT 0 COMMENT '0正常 1已删除',
  PRIMARY KEY (`id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='酒店';


-- ============================================================================
-- 2. 房型
-- ============================================================================
DROP TABLE IF EXISTS `room_type`;
CREATE TABLE `room_type` (
  `id`          bigint        NOT NULL AUTO_INCREMENT,
  `hotel_id`    bigint        NOT NULL,
  `type_name`   varchar(50)   NOT NULL,
  `price`       decimal(10,2) NOT NULL COMMENT '门市价（元/晚）',
  `area`        int           DEFAULT NULL COMMENT '面积 ㎡',
  `bed_num`     int           DEFAULT NULL COMMENT '床位数',
  `rent_type`   varchar(20)   NOT NULL DEFAULT '日租' COMMENT '日租/钟点房/长租',
  `cover_image` varchar(255)  DEFAULT NULL,
  `intro`       varchar(255)  DEFAULT NULL,
  `status`      tinyint       NOT NULL DEFAULT 1 COMMENT '1上架 0下架',
  `create_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`  tinyint       NOT NULL DEFAULT 0 COMMENT '0正常 1已删除',
  PRIMARY KEY (`id`),
  KEY `idx_hotel_status` (`hotel_id`, `status`),
  CONSTRAINT `fk_room_type_hotel` FOREIGN KEY (`hotel_id`)
    REFERENCES `hotel` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房型';


-- ============================================================================
-- 3. 房间（物理房间）
--
--  status 仅表示「此刻的物理状态」，不表示「是否被预订」。
--  千万不要用 room.status 表达预订占用 —— 那会让一间房被未来的订单永久锁死。
-- ============================================================================
DROP TABLE IF EXISTS `room`;
CREATE TABLE `room` (
  `id`           bigint      NOT NULL AUTO_INCREMENT,
  `hotel_id`     bigint      NOT NULL,
  `room_type_id` bigint      NOT NULL,
  `room_num`     varchar(20) NOT NULL COMMENT '房号，同酒店内唯一',
  `floor`        int         NOT NULL,
  `status`       tinyint     NOT NULL DEFAULT 1 COMMENT '物理状态 1空闲 2已入住 3清扫中 4维修中',
  `create_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`   tinyint     NOT NULL DEFAULT 0 COMMENT '0正常 1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_hotel_room` (`hotel_id`, `room_num`),
  KEY `idx_type_status` (`room_type_id`, `status`),
  CONSTRAINT `fk_room_hotel` FOREIGN KEY (`hotel_id`)
    REFERENCES `hotel` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_room_type` FOREIGN KEY (`room_type_id`)
    REFERENCES `room_type` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房间实体（物理房间）';


-- ============================================================================
-- 4. 房型按日库存  ★核心表
--
--  一天一行。下单时对区间内每一天执行条件更新：
--
--    UPDATE room_type_inventory
--       SET booked = booked + 1, version = version + 1
--     WHERE room_type_id = ? AND biz_date = ? AND booked < total;
--
--  影响行数 = 0 表示该日已满，整单回滚。这是防超卖的唯一真源，
--  Redis 只能作为读缓存，不能作为扣减依据。
-- ============================================================================
DROP TABLE IF EXISTS `room_type_inventory`;
CREATE TABLE `room_type_inventory` (
  `id`           bigint   NOT NULL AUTO_INCREMENT,
  `room_type_id` bigint   NOT NULL,
  `biz_date`     date     NOT NULL COMMENT '营业日',
  `total`        int      NOT NULL COMMENT '当日可售总量',
  `booked`       int      NOT NULL DEFAULT 0 COMMENT '当日已占用',
  `version`      int      NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  `update_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_type_date` (`room_type_id`, `biz_date`),
  KEY `idx_date` (`biz_date`),
  CONSTRAINT `fk_inv_room_type` FOREIGN KEY (`room_type_id`)
    REFERENCES `room_type` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房型按日库存（可售量真源）';


-- ============================================================================
-- 5. 用户
--
--  不设 role 列。角色一律通过 user_role 关联，避免"两套真源"打架。
-- ============================================================================
DROP TABLE IF EXISTS `user`;
CREATE TABLE `user` (
  `id`           bigint       NOT NULL AUTO_INCREMENT,
  `phone`        varchar(20)  NOT NULL COMMENT '手机号（登录账号）',
  `password`     varchar(255) DEFAULT NULL COMMENT 'BCrypt 密文',
  `password_set` tinyint      NOT NULL DEFAULT 0 COMMENT '1已设置密码 0未设置',
  `username`     varchar(50)  DEFAULT NULL,
  `avatar`       varchar(255) DEFAULT NULL,
  `status`       tinyint      NOT NULL DEFAULT 1 COMMENT '1正常 0禁用',
  `create_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`   tinyint      NOT NULL DEFAULT 0 COMMENT '0正常 1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户';


-- ============================================================================
-- 6. 实名认证（1:1 用户）
--  verify_status: 1未认证 2已认证 3审核中
--  id_card_no 必须是 AES 密文
-- ============================================================================
DROP TABLE IF EXISTS `user_identity`;
CREATE TABLE `user_identity` (
  `id`            bigint       NOT NULL AUTO_INCREMENT,
  `user_id`       bigint       NOT NULL,
  `real_name`     varchar(50)  NOT NULL,
  `id_card_type`  varchar(20)  NOT NULL DEFAULT 'ID_CARD',
  `id_card_no`    varchar(255) NOT NULL COMMENT '证件号密文',
  `verify_status` tinyint      NOT NULL DEFAULT 1 COMMENT '1未认证 2已认证 3审核中',
  `verify_time`   datetime     DEFAULT NULL,
  `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`),
  UNIQUE KEY `uk_id_card_no` (`id_card_no`),
  CONSTRAINT `fk_identity_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户实名认证';


-- ============================================================================
-- 7. 角色
-- ============================================================================
DROP TABLE IF EXISTS `role`;
CREATE TABLE `role` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `role_name`   varchar(50)  NOT NULL,
  `remark`      varchar(255) DEFAULT NULL,
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_name` (`role_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色';


-- ============================================================================
-- 8. 权限（树形）
--  perm_key 必须与代码 @RequiresPerm 的值完全一致
-- ============================================================================
DROP TABLE IF EXISTS `permission`;
CREATE TABLE `permission` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `perm_name`   varchar(50)  NOT NULL,
  `perm_key`    varchar(100) NOT NULL COMMENT '权限标识',
  `parent_id`   bigint       NOT NULL DEFAULT 0 COMMENT '父权限，0 为顶级',
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_perm_key` (`perm_key`),
  KEY `idx_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限（parent_id=0 为顶级，故不建自引用外键）';


-- ============================================================================
-- 9. 用户-角色
-- ============================================================================
DROP TABLE IF EXISTS `user_role`;
CREATE TABLE `user_role` (
  `id`      bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `role_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`, `role_id`),
  KEY `idx_role` (`role_id`),
  CONSTRAINT `fk_ur_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_ur_role` FOREIGN KEY (`role_id`)
    REFERENCES `role` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户-角色';


-- ============================================================================
-- 10. 角色-权限
-- ============================================================================
DROP TABLE IF EXISTS `role_permission`;
CREATE TABLE `role_permission` (
  `id`      bigint NOT NULL AUTO_INCREMENT,
  `role_id` bigint NOT NULL,
  `perm_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`, `perm_id`),
  KEY `idx_perm` (`perm_id`),
  CONSTRAINT `fk_rp_role` FOREIGN KEY (`role_id`)
    REFERENCES `role` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_rp_perm` FOREIGN KEY (`perm_id`)
    REFERENCES `permission` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-权限';


-- ============================================================================
-- 11. 房间订单
--
--  order_status: 1待支付 2已支付待确认 3已确认 4入住中 5已完成 6已取消 7已退款
--  pay_status:   0未支付 1已支付 2已退款
--  room_id 在支付后分配，下单阶段可为空。
--  一间房的状态变化由入住/退房驱动，不由下单驱动。
-- ============================================================================
DROP TABLE IF EXISTS `room_order`;
CREATE TABLE `room_order` (
  `id`           bigint        NOT NULL AUTO_INCREMENT,
  `order_no`     varchar(50)   NOT NULL COMMENT '业务主键',
  `user_id`      bigint        NOT NULL,
  `room_type_id` bigint        NOT NULL,
  `room_id`      bigint        DEFAULT NULL COMMENT '分配房间，支付后写入',
  `rent_type`    varchar(20)   NOT NULL DEFAULT '日租',
  `check_in`     date          NOT NULL,
  `check_out`    date          NOT NULL,
  `days`         int           NOT NULL COMMENT '间夜数',
  `total_price`  decimal(10,2) NOT NULL COMMENT '原价',
  `pay_price`    decimal(10,2) DEFAULT NULL COMMENT '实付',
  `order_status` tinyint       NOT NULL DEFAULT 1 COMMENT '1待支付 2已支付待确认 3已确认 4入住中 5已完成 6已取消 7已退款',
  `pay_status`   tinyint       NOT NULL DEFAULT 0 COMMENT '0未支付 1已支付 2已退款',
  `pay_time`     datetime      DEFAULT NULL,
  `cancel_time`  datetime      DEFAULT NULL,
  `create_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  KEY `idx_status_time` (`order_status`, `create_time`),
  KEY `idx_type_date` (`room_type_id`, `check_in`, `check_out`),
  KEY `idx_room` (`room_id`),
  CONSTRAINT `fk_order_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_order_room_type` FOREIGN KEY (`room_type_id`)
    REFERENCES `room_type` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_order_room` FOREIGN KEY (`room_id`)
    REFERENCES `room` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房间订单';


-- ============================================================================
-- 12. 订单按日占用明细  ★核心表
--
--  一行 = 一个订单占用某房型的某一天。退订按行回滚 booked，
--  天然支持"订 1 晚"与"订 3 晚"的差异，也天然支持任意日期区间。
-- ============================================================================
DROP TABLE IF EXISTS `order_room_hold`;
CREATE TABLE `order_room_hold` (
  `id`           bigint      NOT NULL AUTO_INCREMENT,
  `order_no`     varchar(50) NOT NULL,
  `room_type_id` bigint      NOT NULL,
  `biz_date`     date        NOT NULL,
  `create_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_date` (`order_no`, `biz_date`),
  KEY `idx_type_date` (`room_type_id`, `biz_date`),
  CONSTRAINT `fk_hold_order` FOREIGN KEY (`order_no`)
    REFERENCES `room_order` (`order_no`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_hold_room_type` FOREIGN KEY (`room_type_id`)
    REFERENCES `room_type` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单按日占用明细';


-- ============================================================================
-- 13. 支付流水
--
--  允许一个订单多条记录（支付失败重试、部分退款）。
--  status: 0未支付 1已支付 2已退款（注意不是"1待支付"）
--  points_used 存积分数，不是金额。
--  transaction_id 唯一，作为支付回调幂等键。
-- ============================================================================
DROP TABLE IF EXISTS `payment`;
CREATE TABLE `payment` (
  `id`             bigint        NOT NULL AUTO_INCREMENT,
  `order_no`       varchar(50)   NOT NULL,
  `user_id`        bigint        NOT NULL,
  `order_amount`   decimal(10,2) NOT NULL COMMENT '订单原金额',
  `pay_amount`     decimal(10,2) NOT NULL COMMENT '实付金额',
  `points_used`    int           NOT NULL DEFAULT 0 COMMENT '抵扣积分数（非金额）',
  `pay_type`       varchar(20)   NOT NULL DEFAULT 'SIMULATION' COMMENT 'SIMULATION/ALIPAY/WECHAT',
  `transaction_id` varchar(100)  DEFAULT NULL COMMENT '第三方流水号（幂等键）',
  `status`         tinyint       NOT NULL DEFAULT 0 COMMENT '0未支付 1已支付 2已退款',
  `pay_time`       datetime      DEFAULT NULL,
  `refund_time`    datetime      DEFAULT NULL,
  `create_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_transaction_id` (`transaction_id`),
  KEY `idx_order_no` (`order_no`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  CONSTRAINT `fk_pay_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_pay_order` FOREIGN KEY (`order_no`)
    REFERENCES `room_order` (`order_no`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付流水';


-- ============================================================================
-- 14. 入住顾客登记
--
--  一个订单可登记多位住客（家庭/团组），故不设 uk_order_no。
--  customer_id_card 一律密文，与 user_identity 保持同等保护级别。
-- ============================================================================
DROP TABLE IF EXISTS `hotel_customer`;
CREATE TABLE `hotel_customer` (
  `id`               bigint       NOT NULL AUTO_INCREMENT,
  `order_no`         varchar(50)  NOT NULL,
  `room_id`          bigint       DEFAULT NULL COMMENT '房间 ID（优先使用）',
  `room_num`         varchar(20)  NOT NULL COMMENT '房号快照',
  `customer_name`    varchar(30)  NOT NULL,
  `customer_phone`   varchar(20)  NOT NULL,
  `customer_id_card` varchar(255) NOT NULL COMMENT '证件号密文',
  `check_in_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `check_out_time`   datetime     DEFAULT NULL,
  `status`           tinyint      NOT NULL DEFAULT 1 COMMENT '1在住 2已退房',
  `create_time`      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order_no` (`order_no`),
  KEY `idx_room_status` (`room_id`, `status`),
  CONSTRAINT `fk_customer_order` FOREIGN KEY (`order_no`)
    REFERENCES `room_order` (`order_no`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_customer_room` FOREIGN KEY (`room_id`)
    REFERENCES `room` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入住顾客登记（一单可多客）';


-- ============================================================================
-- 15. 会员等级
-- ============================================================================
DROP TABLE IF EXISTS `member_level`;
CREATE TABLE `member_level` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `level_name`  varchar(50)  NOT NULL,
  `need_points` int          NOT NULL COMMENT '升级所需累计积分',
  `discount`    decimal(5,2) NOT NULL COMMENT '折扣率，如 0.95',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_need_points` (`need_points`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员等级';


-- ============================================================================
-- 16. 用户会员
-- ============================================================================
DROP TABLE IF EXISTS `user_member`;
CREATE TABLE `user_member` (
  `id`           bigint   NOT NULL AUTO_INCREMENT,
  `user_id`      bigint   NOT NULL,
  `level_id`     bigint   NOT NULL DEFAULT 1,
  `points`       int      NOT NULL DEFAULT 0 COMMENT '当前可用积分',
  `total_points` int      NOT NULL DEFAULT 0 COMMENT '累计获得积分',
  `update_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user` (`user_id`),
  KEY `idx_level` (`level_id`),
  CONSTRAINT `fk_member_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_member_level` FOREIGN KEY (`level_id`)
    REFERENCES `member_level` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户会员';


-- ============================================================================
-- 17. 积分流水（只增不改）
--  type: 1订单获得 2兑换消耗 3年度过期 4退款退回(增加)
--  注意：4 是"退回"，points 为正数
-- ============================================================================
DROP TABLE IF EXISTS `points_record`;
CREATE TABLE `points_record` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `user_id`     bigint       NOT NULL,
  `points`      int          NOT NULL COMMENT '变动值：正增负减',
  `type`        tinyint      NOT NULL COMMENT '1订单获得 2兑换消耗 3年度过期 4退款退回(增)',
  `remark`      varchar(255) DEFAULT NULL,
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  KEY `idx_type` (`type`),
  CONSTRAINT `fk_points_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分流水（仅追加）';


-- ============================================================================
-- 18. 优惠券
-- ============================================================================
DROP TABLE IF EXISTS `coupon`;
CREATE TABLE `coupon` (
  `id`          bigint        NOT NULL AUTO_INCREMENT,
  `user_id`     bigint        NOT NULL,
  `coupon_type` tinyint       NOT NULL DEFAULT 1 COMMENT '1代金券 2升房券',
  `amount`      decimal(10,2) NOT NULL COMMENT '券面额',
  `status`      tinyint       NOT NULL DEFAULT 1 COMMENT '1未使用 2已使用 3已过期',
  `expire_time` datetime      NOT NULL,
  `use_time`    datetime      DEFAULT NULL,
  `create_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_status` (`user_id`, `status`),
  KEY `idx_expire` (`status`, `expire_time`),
  CONSTRAINT `fk_coupon_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='优惠券（下单流程尚未接入）';


-- ============================================================================
-- 19. 评论
--  一单一评；删除用 is_deleted，status 表示是否被隐藏
-- ============================================================================
DROP TABLE IF EXISTS `comment`;
CREATE TABLE `comment` (
  `id`           bigint        NOT NULL AUTO_INCREMENT,
  `order_no`     varchar(50)   NOT NULL COMMENT '评价来源订单',
  `user_id`      bigint        NOT NULL,
  `room_type_id` bigint        NOT NULL,
  `content`      text          NOT NULL,
  `score`        tinyint       NOT NULL COMMENT '1-5 分',
  `images`       varchar(1000) DEFAULT NULL COMMENT '图片 URL 的 JSON 数组',
  `status`       tinyint       NOT NULL DEFAULT 1 COMMENT '1正常 2已隐藏（违规）',
  `is_top`       tinyint       NOT NULL DEFAULT 0 COMMENT '1置顶 0否',
  `create_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted`   tinyint       NOT NULL DEFAULT 0 COMMENT '0正常 1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_type_time` (`room_type_id`, `create_time`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  CONSTRAINT `fk_comment_order` FOREIGN KEY (`order_no`)
    REFERENCES `room_order` (`order_no`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_comment_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_comment_room_type` FOREIGN KEY (`room_type_id`)
    REFERENCES `room_type` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评论';


-- ============================================================================
-- 20. 评论回复 / 追评
-- ============================================================================
DROP TABLE IF EXISTS `comment_reply`;
CREATE TABLE `comment_reply` (
  `id`            bigint       NOT NULL AUTO_INCREMENT,
  `comment_id`    bigint       NOT NULL,
  `reply_type`    tinyint      NOT NULL DEFAULT 1 COMMENT '1商家回复 2用户追评',
  `reply_user_id` bigint       DEFAULT NULL,
  `content`       varchar(500) NOT NULL,
  `status`        tinyint      NOT NULL DEFAULT 1 COMMENT '1显示 0隐藏',
  `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_comment` (`comment_id`),
  KEY `idx_user` (`reply_user_id`),
  CONSTRAINT `fk_reply_comment` FOREIGN KEY (`comment_id`)
    REFERENCES `comment` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_reply_user` FOREIGN KEY (`reply_user_id`)
    REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评论回复 / 追评';


-- ============================================================================
-- 21. 评论点赞
-- ============================================================================
DROP TABLE IF EXISTS `comment_like`;
CREATE TABLE `comment_like` (
  `id`          bigint   NOT NULL AUTO_INCREMENT,
  `comment_id`  bigint   NOT NULL,
  `user_id`     bigint   NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_comment_user` (`comment_id`, `user_id`),
  KEY `idx_user` (`user_id`),
  CONSTRAINT `fk_like_comment` FOREIGN KEY (`comment_id`)
    REFERENCES `comment` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_like_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评论点赞';


-- ============================================================================
-- 22. 评论举报
-- ============================================================================
DROP TABLE IF EXISTS `comment_report`;
CREATE TABLE `comment_report` (
  `id`            bigint       NOT NULL AUTO_INCREMENT,
  `comment_id`    bigint       NOT NULL,
  `reporter_id`   bigint       NOT NULL,
  `reason`        varchar(255) DEFAULT NULL,
  `status`        tinyint      NOT NULL DEFAULT 1 COMMENT '1待处理 2已隐藏 3已忽略',
  `handler_id`    bigint       DEFAULT NULL,
  `handle_remark` varchar(255) DEFAULT NULL,
  `handle_time`   datetime     DEFAULT NULL,
  `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_comment_reporter` (`comment_id`, `reporter_id`),
  KEY `idx_status` (`status`),
  KEY `idx_reporter` (`reporter_id`),
  KEY `idx_handler` (`handler_id`),
  CONSTRAINT `fk_report_comment` FOREIGN KEY (`comment_id`)
    REFERENCES `comment` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_report_user` FOREIGN KEY (`reporter_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_report_handler` FOREIGN KEY (`handler_id`)
    REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评论举报';


-- ============================================================================
-- 23. 收藏
-- ============================================================================
DROP TABLE IF EXISTS `collect`;
CREATE TABLE `collect` (
  `id`           bigint      NOT NULL AUTO_INCREMENT,
  `user_id`      bigint      NOT NULL,
  `room_type_id` bigint      NOT NULL,
  `tag`          varchar(50) NOT NULL DEFAULT '默认' COMMENT '收藏夹标签',
  `create_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_type` (`user_id`, `room_type_id`),
  KEY `idx_user_tag` (`user_id`, `tag`),
  KEY `idx_room_type` (`room_type_id`),
  CONSTRAINT `fk_collect_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_collect_room_type` FOREIGN KEY (`room_type_id`)
    REFERENCES `room_type` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收藏';


-- ============================================================================
-- 24. 收藏标签
-- ============================================================================
DROP TABLE IF EXISTS `collect_tag`;
CREATE TABLE `collect_tag` (
  `id`          bigint      NOT NULL AUTO_INCREMENT,
  `user_id`     bigint      NOT NULL,
  `tag_name`    varchar(50) NOT NULL,
  `create_time` datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_tag` (`user_id`, `tag_name`),
  CONSTRAINT `fk_tag_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收藏标签';


-- ============================================================================
-- 25. 点餐商品
-- ============================================================================
DROP TABLE IF EXISTS `food_product`;
CREATE TABLE `food_product` (
  `id`          bigint        NOT NULL AUTO_INCREMENT,
  `name`        varchar(100)  NOT NULL,
  `price`       decimal(10,2) NOT NULL,
  `stock`       int           NOT NULL DEFAULT 999,
  `cover_image` varchar(255)  DEFAULT NULL,
  `type`        varchar(50)   NOT NULL DEFAULT '零食/饮品',
  `status`      tinyint       NOT NULL DEFAULT 1 COMMENT '1上架 0下架',
  `create_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`  tinyint       NOT NULL DEFAULT 0 COMMENT '0正常 1已删除',
  PRIMARY KEY (`id`),
  KEY `idx_status_type` (`status`, `type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='点餐商品';


-- ============================================================================
-- 26. 点餐订单
--  delivery_time 已改名为 estimate_minutes（预计配送分钟数）
-- ============================================================================
DROP TABLE IF EXISTS `food_order`;
CREATE TABLE `food_order` (
  `id`               bigint        NOT NULL AUTO_INCREMENT,
  `order_no`         varchar(50)   NOT NULL,
  `user_id`          bigint        NOT NULL,
  `room_num`         varchar(20)   NOT NULL,
  `total_price`      decimal(10,2) NOT NULL COMMENT '原价',
  `pay_price`        decimal(10,2) NOT NULL COMMENT '实付',
  `pay_status`       tinyint       NOT NULL DEFAULT 0 COMMENT '0未支付 1已支付',
  `order_status`     tinyint       NOT NULL DEFAULT 0 COMMENT '0待支付 1待接单 2配送中 3已送达 4已取消',
  `customer_name`    varchar(30)   DEFAULT NULL,
  `customer_phone`   varchar(20)   DEFAULT NULL,
  `pay_time`         datetime      DEFAULT NULL,
  `estimate_minutes` int           NOT NULL DEFAULT 15 COMMENT '预计配送分钟数',
  `create_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  KEY `idx_status_time` (`order_status`, `create_time`),
  CONSTRAINT `fk_food_order_user` FOREIGN KEY (`user_id`)
    REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='点餐订单';


-- ============================================================================
-- 27. 点餐订单明细（商品信息以快照为准，商品删除不影响历史）
-- ============================================================================
DROP TABLE IF EXISTS `food_order_item`;
CREATE TABLE `food_order_item` (
  `id`            bigint        NOT NULL AUTO_INCREMENT,
  `order_no`      varchar(50)   NOT NULL,
  `product_id`    bigint        DEFAULT NULL COMMENT '商品删除后置空，快照仍保留',
  `product_name`  varchar(100)  NOT NULL COMMENT '下单时名称快照',
  `product_price` decimal(10,2) NOT NULL COMMENT '下单时单价快照',
  `count`         int           NOT NULL DEFAULT 1,
  `create_time`   datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order_no` (`order_no`),
  KEY `idx_product` (`product_id`),
  CONSTRAINT `fk_item_order` FOREIGN KEY (`order_no`)
    REFERENCES `food_order` (`order_no`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_item_product` FOREIGN KEY (`product_id`)
    REFERENCES `food_product` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='点餐订单明细';


-- ============================================================================
-- 28. 保洁任务
--  status: 1待分配 2已分配 3进行中 4已完成 5异常
-- ============================================================================
DROP TABLE IF EXISTS `clean_task`;
CREATE TABLE `clean_task` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `room_id`     bigint       NOT NULL,
  `room_num`    varchar(20)  NOT NULL COMMENT '房号快照',
  `cleaner_id`  bigint       DEFAULT NULL,
  `status`      tinyint      NOT NULL DEFAULT 1 COMMENT '1待分配 2已分配 3进行中 4已完成 5异常',
  `assign_time` datetime     DEFAULT NULL,
  `start_time`  datetime     DEFAULT NULL,
  `finish_time` datetime     DEFAULT NULL,
  `error_desc`  varchar(255) DEFAULT NULL,
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_room` (`room_id`),
  KEY `idx_cleaner_status` (`cleaner_id`, `status`),
  KEY `idx_status_time` (`status`, `create_time`),
  CONSTRAINT `fk_clean_room` FOREIGN KEY (`room_id`)
    REFERENCES `room` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_clean_user` FOREIGN KEY (`cleaner_id`)
    REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='保洁任务';


-- ============================================================================
-- 29. 操作日志（不建外键：日志必须在用户删除后仍可追溯）
-- ============================================================================
DROP TABLE IF EXISTS `sys_log`;
CREATE TABLE `sys_log` (
  `id`             bigint       NOT NULL AUTO_INCREMENT,
  `user_id`        bigint       DEFAULT NULL,
  `username`       varchar(50)  DEFAULT NULL,
  `operation`      varchar(100) DEFAULT NULL COMMENT '操作描述',
  `method`         varchar(255) DEFAULT NULL COMMENT '类名.方法名',
  `params`         text         COMMENT '请求参数 JSON（必须脱敏）',
  `execution_time` int          DEFAULT NULL COMMENT '耗时 ms',
  `ip`             varchar(50)  DEFAULT NULL,
  `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_create_time` (`create_time`),
  KEY `idx_user_time` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志';


-- 旧的 ai_report 表已移除：代码中无 entity/mapper，属死表。
-- AI 模块落地时再建，届时带上 trace_id、人工确认状态、回写结果字段。


-- ============================================================================
--                            初 始 化 数 据
-- ============================================================================

INSERT INTO `hotel` (`id`, `name`, `address`, `phone`, `intro`, `star`, `status`) VALUES
(1, '星辰大酒店', '上海市浦东新区张江路 188 号', '021-88888888', '高端商务型酒店，近地铁 2 号线', '五星级', 1),
(2, '云栖精品酒店', '杭州市西湖区文三路 66 号', '0571-66666666', '湖畔精品酒店，适合休闲出行', '四星级', 1);

INSERT INTO `room_type` (`id`, `hotel_id`, `type_name`, `price`, `area`, `bed_num`, `rent_type`, `intro`, `status`) VALUES
(1, 1, '高级大床房', 328.00, 25, 1, '日租', '25㎡ · 1.8m 大床 · 含双早', 1),
(2, 1, '豪华双床房', 428.00, 32, 2, '日租', '32㎡ · 两张 1.2m 床 · 含双早', 1),
(3, 2, '湖景大床房', 298.00, 22, 1, '日租', '22㎡ · 落地窗观湖', 1);

-- 两家酒店都有 1001 / 1002 房号：验证 uk_hotel_room 生效
INSERT INTO `room` (`hotel_id`, `room_type_id`, `room_num`, `floor`, `status`) VALUES
(1, 1, '1001', 10, 1),
(1, 1, '1002', 10, 1),
(1, 2, '1003', 10, 1),
(2, 3, '1001', 5, 1),
(2, 3, '1002', 5, 1);

INSERT INTO `member_level` (`id`, `level_name`, `need_points`, `discount`) VALUES
(1, '普通会员', 0,    1.00),
(2, '银卡会员', 1000, 0.95),
(3, '金卡会员', 3000, 0.90),
(4, '钻石会员', 8000, 0.85);

INSERT INTO `role` (`id`, `role_name`, `remark`) VALUES
(1, '超级管理员', '拥有全部权限'),
(2, '前台操作员', '订单办理、房态查看'),
(3, '保洁人员',   '清扫任务'),
(4, '运营管理员', '商品、评论、统计');

-- 权限分组（parent_id = 0）
INSERT INTO `permission` (`id`, `perm_name`, `perm_key`, `parent_id`) VALUES
(1, '系统管理',   'system',  0),
(2, '酒店与房型', 'hotel',   0),
(3, '订单与支付', 'order',   0),
(4, '餐饮与保洁', 'service', 0),
(5, '评论社区',   'comment', 0);

-- 叶子权限：与代码中 @RequiresPerm 的 15 个 key 一一对应
INSERT INTO `permission` (`id`, `perm_name`, `perm_key`, `parent_id`) VALUES
(6,  '用户管理',     'system:user:manage',   1),
(7,  '角色权限管理', 'system:role:manage',   1),
(8,  '操作日志',     'system:log:manage',    1),
(9,  '积分管理',     'system:points:manage', 1),
(10, '酒店管理',     'hotel:manage',         2),
(11, '房间管理',     'room:manage',          2),
(12, '房型管理',     'room:type:manage',     2),
(13, '订单管理',     'order:manage',         3),
(14, '支付管理',     'payment:manage',       3),
(15, '住客管理',     'customer:manage',      3),
(16, '餐饮管理',     'food:manage',          4),
(17, '保洁任务管理', 'clean:task:manage',    4),
(18, 'AI 生成清扫',  'clean:task:ai',        4),
(19, '我的保洁任务', 'clean:task:my',        4),
(20, '评论管理',     'comment:manage',       5);

-- 超级管理员 = 全部权限
INSERT INTO `role_permission` (`role_id`, `perm_id`)
SELECT 1, `id` FROM `permission`;

-- 前台操作员
INSERT INTO `role_permission` (`role_id`, `perm_id`) VALUES
(2, 12), (2, 13), (2, 14), (2, 15);

-- 保洁人员：只看自己的任务
INSERT INTO `role_permission` (`role_id`, `perm_id`) VALUES (3, 19);

-- 运营管理员
INSERT INTO `role_permission` (`role_id`, `perm_id`) VALUES
(4, 12), (4, 16), (4, 20);


-- ============================================================================
--  首个管理员的创建步骤（系统不预置用户，密码是 BCrypt 密文，无法写死）
--
--   1) 调 POST /api/user/login?phone=13800000000&code=123456 完成自动注册
--   2) 执行（把 1 换成你的 user.id）：
--
--        INSERT INTO `user_role` (`user_id`, `role_id`) VALUES (1, 1);
--
--   3) 之后该用户即拥有全部 20 项权限，管理端接口全部可用。
--      注意：本 schema 已删除 user.role 列，因此旧代码的"role=3 直接放行"
--      短路逻辑必须一并移除，否则会读到不存在的列而报错。
-- ============================================================================

SET FOREIGN_KEY_CHECKS = 1;
