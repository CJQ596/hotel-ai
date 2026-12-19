package com.hotel.system.controller;

import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.booking.StayDates;
import com.hotel.system.service.CleanerDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 管理端只读投影，写入仍由各业务服务处理。 */
@RestController
@RequestMapping("/admin/operations")
@RequiredArgsConstructor
public class OperationsController {
    private final JdbcTemplate db;
    private final CleanerDirectory directory;

    @GetMapping("/overview")
    @RequiresPerm("order:manage")
    public R<Map<String, Object>> overview() {
        LocalDate today = LocalDate.now(StayDates.ZONE);
        var metrics = db.queryForMap("""
            SELECT COUNT(CASE WHEN order_status IN (2,3) AND check_in=? THEN 1 END) arrivals,
                   COUNT(CASE WHEN order_status=4 THEN 1 END) staying,
                   COUNT(CASE WHEN order_status=4 AND check_out=? THEN 1 END) departures,
                   COALESCE(SUM(CASE WHEN pay_status=1 AND pay_time>=? AND pay_time<? THEN pay_price ELSE 0 END),0) revenue
            FROM room_order
            """, today, today, today, today.plusDays(1));
        metrics.put("trend", db.queryForList("""
            SELECT check_in AS day, COUNT(*) AS amount FROM room_order
            WHERE check_in>=? AND check_in<? AND order_status IN (2,3)
            GROUP BY check_in ORDER BY check_in
            """, today, today.plusDays(7)));
        return R.success(metrics);
    }

    @GetMapping("/hotels")
    @RequiresPerm("hotel:manage")
    public R<List<Map<String, Object>>> hotels() {
        return R.success(db.queryForList("""
            SELECT id,name,address,phone,intro,star,status FROM hotel WHERE is_deleted=0 ORDER BY id
            """));
    }

    @GetMapping("/typeOptions")
    @RequiresPerm("room:manage")
    public R<List<Map<String, Object>>> typeOptions() {
        return R.success(db.queryForList("""
            SELECT t.id,CONCAT(h.name,' · ',t.type_name) label
            FROM room_type t JOIN hotel h ON h.id=t.hotel_id WHERE t.is_deleted=0 AND h.is_deleted=0
            """));
    }

    @GetMapping("/hotelOptions")
    @RequiresPerm("room:type:manage")
    public R<List<Map<String, Object>>> hotelOptions() {
        return R.success(db.queryForList("SELECT id,name label FROM hotel WHERE is_deleted=0 ORDER BY id"));
    }

    @GetMapping("/rooms")
    @RequiresPerm("room:manage")
    public R<List<Map<String, Object>>> rooms() {
        return R.success(db.queryForList("""
            SELECT r.id,r.room_type_id roomTypeId,h.name hotelName,t.type_name typeName,
                   r.room_num roomNum,r.floor,r.status
            FROM room r JOIN room_type t ON t.id=r.room_type_id JOIN hotel h ON h.id=r.hotel_id
            WHERE r.is_deleted=0 ORDER BY h.id,r.floor,r.room_num
            """));
    }

    @GetMapping("/dispatch")
    @RequiresPerm("clean:task:manage")
    public R<Map<String, Object>> dispatch() {
        var rooms = db.queryForList("""
            SELECT r.id,CONCAT(h.name,' · ',r.room_num) label FROM room r JOIN hotel h ON h.id=r.hotel_id
            WHERE r.is_deleted=0 AND r.status IN (1,3)
              AND NOT EXISTS (SELECT 1 FROM clean_task c WHERE c.room_id=r.id AND c.status<>4)
            ORDER BY h.id,r.room_num
            """);
        return R.success(Map.of("rooms", rooms, "staff", directory.list()));
    }

    @GetMapping("/members")
    @RequiresPerm("system:points:manage")
    public R<List<Map<String, Object>>> members() {
        return R.success(db.queryForList("""
            SELECT u.id,u.username,l.level_name levelName,m.points,m.total_points totalPoints,
                (SELECT COUNT(*) FROM coupon c WHERE c.user_id=u.id AND c.status=1 AND c.expire_time>NOW()) coupons
            FROM user_member m JOIN user u ON m.user_id=u.id JOIN member_level l ON m.level_id=l.id
            WHERE u.is_deleted=0 ORDER BY m.update_time DESC LIMIT 200
            """));
    }

    @GetMapping("/accounts")
    @RequiresPerm("system:user:manage")
    public R<List<Map<String, Object>>> accounts(@RequestParam(defaultValue="") String search) {
        return R.success(db.queryForList("""
            SELECT u.id,u.username,CONCAT(LEFT(u.phone,3),'****',RIGHT(u.phone,4)) phone,u.status,
                   GROUP_CONCAT(r.role_name ORDER BY r.id SEPARATOR ' / ') roles
            FROM user u LEFT JOIN user_role ur ON ur.user_id=u.id LEFT JOIN role r ON r.id=ur.role_id
            WHERE u.is_deleted=0 AND (u.phone=? OR u.username LIKE CONCAT('%',?,'%') OR ?='')
            GROUP BY u.id ORDER BY u.id DESC LIMIT 100
            """,search,search,search));
    }

    @GetMapping("/meals")
    @RequiresPerm("order:manage")
    public R<List<Map<String, Object>>> meals() {
        return R.success(db.queryForList("""
            SELECT f.id,f.order_no orderNo,h.name hotelName,f.room_num roomNum,f.order_status orderStatus,
                   f.pay_price payPrice,(SELECT GROUP_CONCAT(CONCAT(i.product_name,' × ',i.count) SEPARATOR '、')
                   FROM food_order_item i WHERE i.order_no=f.order_no) items
            FROM food_order f LEFT JOIN room_order o ON o.id=f.room_order_id LEFT JOIN room r ON r.id=o.room_id
            LEFT JOIN hotel h ON h.id=r.hotel_id ORDER BY f.order_status IN (1,2) DESC,f.id DESC LIMIT 100
            """));
    }
}
