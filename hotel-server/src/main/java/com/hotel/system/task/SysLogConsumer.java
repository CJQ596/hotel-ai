package com.hotel.system.task;

import com.hotel.system.entity.SysLog;
import com.hotel.system.service.SysLogService;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 异步日志消费者：从内存队列批量消费 sys_log，批量插入数据库
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysLogConsumer implements CommandLineRunner {

    /** 全局日志队列，供 LogAspect 写入 */
    public static final LinkedBlockingQueue<SysLog> LOG_QUEUE = new LinkedBlockingQueue<>(10000);

    private final SysLogService sysLogService;
    private volatile boolean running = true;
    private Thread consumerThread;

    @Override
    public void run(String... args) {
        consumerThread = new Thread(() -> {
            log.info("SysLogConsumer 启动，等待日志...");
            List<SysLog> batch = new ArrayList<>();
            long lastFlush = System.currentTimeMillis();

            while (running) {
                try {
                    SysLog sysLog = LOG_QUEUE.poll(3, TimeUnit.SECONDS);
                    if (sysLog != null) {
                        batch.add(sysLog);
                    }

                    boolean batchFull = batch.size() >= 10;
                    boolean timeout = !batch.isEmpty()
                            && System.currentTimeMillis() - lastFlush >= 3000;

                    if (batchFull || timeout) {
                        sysLogService.saveLogBatch(new ArrayList<>(batch));
                        batch.clear();
                        lastFlush = System.currentTimeMillis();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("SysLogConsumer 批量写入失败", e);
                }
            }

            // 停机前刷掉剩余日志
            if (!batch.isEmpty()) {
                try {
                    sysLogService.saveLogBatch(new ArrayList<>(batch));
                    batch.clear();
                } catch (Exception e) {
                    log.error("SysLogConsumer 停机刷新失败", e);
                }
            }
            log.info("SysLogConsumer 已停止");
        }, "sys-log-consumer");
        consumerThread.setDaemon(true);
        consumerThread.start();
    }

    @PreDestroy
    public void shutdown() {
        running = false;
        if (consumerThread != null) {
            consumerThread.interrupt();
        }
    }
}
