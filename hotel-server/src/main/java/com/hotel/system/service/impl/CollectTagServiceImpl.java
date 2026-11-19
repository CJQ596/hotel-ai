package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.CollectTag;
import com.hotel.system.mapper.CollectTagMapper;
import com.hotel.system.service.CollectTagService;
import org.springframework.stereotype.Service;

@Service
public class CollectTagServiceImpl extends ServiceImpl<CollectTagMapper, CollectTag>
        implements CollectTagService {}
