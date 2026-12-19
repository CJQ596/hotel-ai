package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("room")
public class Room {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer isDeleted;
    private Long hotelId;

    //房间类型ID
    private Long roomTypeId;

    //房间编号
    private String roomNum;

    //楼层
    private Integer floor;

    //状态 1空闲 2入住 3清扫 4维修
    private Integer status;

    //创建时间
    private LocalDateTime createTime;

    //更新时间
    private LocalDateTime updateTime;
}
