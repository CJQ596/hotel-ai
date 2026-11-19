package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.CommentReply;
import com.hotel.system.mapper.CommentReplyMapper;
import com.hotel.system.service.CommentReplyService;
import org.springframework.stereotype.Service;

@Service
public class CommentReplyServiceImpl extends ServiceImpl<CommentReplyMapper, CommentReply>
        implements CommentReplyService {}
