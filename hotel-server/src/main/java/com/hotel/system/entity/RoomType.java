package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("room_type")
public class RoomType {

    @TableId(type = IdType.AUTO)
    private Long id;

    //酒店ID
    private Long hotelId;

    //房间类型名称
    private String typeName;

    //房间价格
    private BigDecimal price;

    //房间面积
    private Integer area;

    //床数
    private Integer bedNum;

    //出租类型:钟点房、日租房、长租房
    private String rentType;

    //图片
    private String coverImage;

    //房型介绍
    private String intro;

    //状态 0-下架 1-上架
    private Integer status;

    //创建时间
    private LocalDateTime createTime;

    //更新时间
    private LocalDateTime updateTime;

    //是否删除 0-否 1-是
    private Integer isDeleted;
}
