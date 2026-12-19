package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 房型按日库存（一天一行，可售量真源）。
 *
 * <p>不通过 {@code updateById} 修改 booked：并发安全依赖
 * {@code UPDATE ... WHERE booked < total} 的行锁语义，见
 * {@link com.hotel.system.mapper.RoomTypeInventoryMapper#tryBook}。
 */
@Data
@TableName("room_type_inventory")
public class RoomTypeInventory {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long roomTypeId;

    /** 营业日 */
    private LocalDate bizDate;

    /** 当日可售总量 */
    private Integer total;

    /** 当日已占用 */
    private Integer booked;

    private Integer version;

    private LocalDateTime updateTime;
}
