-- 只读检查。先选择目标库，四个结果集依次为超时待支付、占用不全、库存不符、房号冲突。
SELECT id, create_time, days FROM room_order
WHERE order_status = 1 AND create_time <= DATE_SUB(NOW(), INTERVAL 30 MINUTE);

SELECT o.id, o.days, COUNT(h.id) AS held
FROM room_order o LEFT JOIN order_room_hold h ON h.order_no = o.order_no
WHERE o.order_status IN (1, 2, 3, 4)
GROUP BY o.id, o.days
HAVING held <> o.days OR SUM(h.room_type_id <> o.room_type_id
    OR h.biz_date < o.check_in OR h.biz_date >= o.check_out) > 0;

WITH held AS (
    SELECT room_type_id, biz_date, COUNT(*) AS cnt
    FROM order_room_hold GROUP BY room_type_id, biz_date
)
SELECT i.room_type_id, i.biz_date, i.booked, COALESCE(h.cnt, 0) AS held
FROM room_type_inventory i LEFT JOIN held h USING (room_type_id, biz_date)
WHERE i.booked <> COALESCE(h.cnt, 0) OR i.booked > i.total OR i.booked < 0
UNION ALL
SELECT h.room_type_id, h.biz_date, NULL, h.cnt
FROM held h LEFT JOIN room_type_inventory i USING (room_type_id, biz_date)
WHERE i.id IS NULL;

SELECT room_id, COUNT(*) AS staying FROM room_order
WHERE order_status = 4 GROUP BY room_id HAVING staying > 1 OR room_id IS NULL;
