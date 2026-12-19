package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hotel")
public class Hotel {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer isDeleted;

    //酒店名称
    private String name;

    //酒店地址
    private String address;

    //酒店电话
    private String phone;

    //酒店图片
    private String coverImage;

    //酒店介绍
    private String intro;

    //酒店星级
    private String star;

    //酒店状态
    private Integer status;

    //创建时间
    private LocalDateTime createTime;

    //更新时间
    private LocalDateTime updateTime;
}
