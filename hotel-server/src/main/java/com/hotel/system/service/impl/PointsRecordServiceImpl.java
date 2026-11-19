package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.PointsRecord;
import com.hotel.system.mapper.PointsRecordMapper;
import com.hotel.system.service.PointsRecordService;
import org.springframework.stereotype.Service;

@Service
public class PointsRecordServiceImpl
        extends ServiceImpl<PointsRecordMapper, PointsRecord>
        implements PointsRecordService {
}
