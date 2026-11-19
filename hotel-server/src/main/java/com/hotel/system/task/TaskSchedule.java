package com.hotel.system.task;

import com.hotel.system.service.CommentService;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.service.RoomOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class TaskSchedule {

    @Autowired
    private RoomOrderService roomOrderService;
    @Autowired
    private MemberPointsService memberPointsService;
    @Autowired
    private CommentService commentService;

    /**
     * 每分钟执行一次：处理30分钟超时未支付订单
     */
    @Scheduled(fixedDelay = 1000 * 60)
    public void closeUnPayOrder() {
        roomOrderService.processTimeoutOrders();
    }

    /**
     * 每天凌晨自动完结到期订单、释放房间
     */
    @Scheduled(cron = "0 30 0 * * ?")
    public void autoFinishExpiredOrder() {
        log.info("定时任务执行：凌晨自动完结到期订单、释放房间");
    }

    /**
     * 每年12月31日20:00执行：年度积分过期
     * 分批处理，每批500人
     */
    @Scheduled(cron = "0 0 20 31 12 ?")
    public void annualPointsExpiration() {
        log.info("年度积分过期处理开始");
        int batchSize = 500;
        int totalBatches = 0;
        int totalExpired = 0;
        while (true) {
            int expired = memberPointsService.processAnnualExpiration(batchSize);
            if (expired == 0) break;
            totalExpired += expired;
            totalBatches++;
            log.info("积分过期处理第{}批完成, 本批过期{}积分", totalBatches, expired);
        }
        log.info("年度积分过期处理完成: 共{}批, 过期{}积分", totalBatches, totalExpired);
    }

    /**
     * 每天凌晨3点执行：Redis点赞数据同步到DB
     */
    @Scheduled(cron = "0 0 3 * * ?")
    public void syncCommentLikes() {
        log.info("评论点赞数据同步开始");
        int count = commentService.syncLikesFromRedis();
        log.info("评论点赞数据同步完成: synced={}", count);
    }
}
