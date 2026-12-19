-- 仅旧库执行一次。历史餐单没有可靠的入住关联，保留 NULL。
ALTER TABLE food_order ADD COLUMN room_order_id BIGINT DEFAULT NULL COMMENT '关联在住订单' AFTER user_id;
