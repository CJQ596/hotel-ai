package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.OrderRoomHold;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface OrderRoomHoldMapper extends BaseMapper<OrderRoomHold> {

    /**
     * 批量写入订单占用明细。调用前 order 必须已落库（表上有指向
     * {@code room_order.order_no} 的外键）。
     */
    @Insert("<script>" +
            "INSERT INTO order_room_hold (order_no, room_type_id, biz_date) VALUES " +
            "<foreach collection='dates' item='d' separator=','>" +
            "(#{orderNo}, #{roomTypeId}, #{d})" +
            "</foreach>" +
            "</script>")
    int insertBatch(@Param("orderNo") String orderNo,
                    @Param("roomTypeId") Long roomTypeId,
                    @Param("dates") List<LocalDate> dates);

    @Select("SELECT id, order_no, room_type_id, biz_date, create_time " +
            "FROM order_room_hold WHERE order_no = #{orderNo} ORDER BY biz_date")
    List<OrderRoomHold> selectByOrderNo(@Param("orderNo") String orderNo);

    @Delete("DELETE FROM order_room_hold WHERE order_no = #{orderNo}")
    int deleteByOrderNo(@Param("orderNo") String orderNo);
}
