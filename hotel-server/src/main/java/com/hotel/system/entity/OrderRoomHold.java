package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 订单按日占用明细：一行 = 一个订单占用某房型的某一天。
 *
 * <p>它是「退订时该释放哪几天」的唯一依据，也是按日库存与订单之间的对账凭证。
 */
@Data
@TableName("order_room_hold")
public class OrderRoomHold {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long roomTypeId;

    private LocalDate bizDate;

    private LocalDateTime createTime;
}
