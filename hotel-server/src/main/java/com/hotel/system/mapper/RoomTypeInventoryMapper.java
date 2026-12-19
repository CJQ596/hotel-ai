package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.RoomTypeInventory;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface RoomTypeInventoryMapper extends BaseMapper<RoomTypeInventory> {

    /**
     * 幂等补齐区间内的日库存行。已存在的行不改动 total（容量调整走运维任务），
     * 避免并发下单时把 total 改小导致 booked > total。
     */
    @Insert("<script>" +
            "INSERT INTO room_type_inventory (room_type_id, biz_date, total, booked) VALUES " +
            "<foreach collection='dates' item='d' separator=','>" +
            "(#{roomTypeId}, #{d}, #{total}, 0)" +
            "</foreach>" +
            " ON DUPLICATE KEY UPDATE total = total" +
            "</script>")
    int ensureRows(@Param("roomTypeId") Long roomTypeId,
                   @Param("dates") List<LocalDate> dates,
                   @Param("total") int total);

    /**
     * 占用某一天：{@code booked < total} 由 InnoDB 行锁保证原子性，影响行数为 0 即该日已满。
     * 这是全系统唯一的防超卖判定点，调用方不需要任何分布式锁。
     */
    @Update("UPDATE room_type_inventory SET booked = booked + 1, version = version + 1 " +
            "WHERE room_type_id = #{roomTypeId} AND biz_date = #{bizDate} AND booked < total")
    int tryBook(@Param("roomTypeId") Long roomTypeId, @Param("bizDate") LocalDate bizDate);

    /** 释放某一天，{@code booked > 0} 兜底，避免脏数据把 booked 减成负数。 */
    @Update("UPDATE room_type_inventory SET booked = booked - 1, version = version + 1 " +
            "WHERE room_type_id = #{roomTypeId} AND biz_date = #{bizDate} AND booked > 0")
    int release(@Param("roomTypeId") Long roomTypeId, @Param("bizDate") LocalDate bizDate);

    /** 按物理房间数重算某房型自 from 起的日库存总量（不动已占用数）。 */
    @Update("UPDATE room_type_inventory SET total = #{total}, version = version + 1 " +
            "WHERE room_type_id = #{roomTypeId} AND biz_date >= #{fromDate} " +
            "AND total <> #{total} AND booked <= #{total}")
    int refreshTotal(@Param("roomTypeId") Long roomTypeId,
                     @Param("fromDate") LocalDate fromDate,
                     @Param("total") int total);

    @Select("""
            <script>
            SELECT room_type_id, biz_date, total, booked FROM room_type_inventory
             WHERE room_type_id IN
             <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
               AND biz_date >= #{from} AND biz_date &lt; #{to}
            </script>
            """)
    List<RoomTypeInventory> selectRange(@Param("ids") List<Long> ids,
                                        @Param("from") LocalDate from,
                                        @Param("to") LocalDate to);
}
