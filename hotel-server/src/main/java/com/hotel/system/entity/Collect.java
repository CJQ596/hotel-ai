package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("collect")
public class Collect {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long roomTypeId;

    private String tag;

    private LocalDateTime createTime;
}
