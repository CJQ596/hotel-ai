package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.CommentReport;
import com.hotel.system.mapper.CommentReportMapper;
import com.hotel.system.service.CommentReportService;
import org.springframework.stereotype.Service;

@Service
public class CommentReportServiceImpl extends ServiceImpl<CommentReportMapper, CommentReport>
        implements CommentReportService {}
