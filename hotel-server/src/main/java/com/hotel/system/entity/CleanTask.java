package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("clean_task")
public class CleanTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long roomId;

    private String roomNum;

    private Long cleanerId;

    /** 1待分配 2已分配 3进行中 4已完成 5异常 */
    private Integer status;

    private LocalDateTime assignTime;

    private LocalDateTime startTime;

    private LocalDateTime finishTime;

    private String errorDesc;

    private LocalDateTime createTime;
}
