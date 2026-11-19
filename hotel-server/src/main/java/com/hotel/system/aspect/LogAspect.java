package com.hotel.system.aspect;

import com.alibaba.fastjson.JSON;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.entity.SysLog;
import com.hotel.system.entity.User;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.task.SysLogConsumer;
import com.hotel.system.util.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class LogAspect {

    private final UserMapper userMapper;

    @Pointcut("@annotation(com.hotel.system.annotation.LogRecord)")
    public void logPointCut() {}

    @Around("logPointCut()")
    public Object around(ProceedingJoinPoint point) throws Throwable {
        long beginTime = System.currentTimeMillis();
        Object result = point.proceed();
        long costTime = System.currentTimeMillis() - beginTime;

        try {
            buildAndEnqueue(point, costTime);
        } catch (Exception e) {
            log.error("日志入队失败", e);
        }

        return result;
    }

    private void buildAndEnqueue(ProceedingJoinPoint joinPoint, long costTime) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();

        SysLog sysLog = new SysLog();

        LogRecord logRecord = method.getAnnotation(LogRecord.class);
        if (logRecord != null) {
            sysLog.setOperation(logRecord.value());
        }

        String className = joinPoint.getTarget().getClass().getName();
        String methodName = signature.getName();
        sysLog.setMethod(className + "." + methodName);

        Object[] args = joinPoint.getArgs();
        if (args != null && args.length > 0) {
            // 过滤掉 HttpServletRequest/Response 等不可序列化参数
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof HttpServletRequest
                        || args[i] instanceof jakarta.servlet.http.HttpServletResponse) {
                    continue;
                }
                if (sb.length() > 0) sb.append(", ");
                try {
                    sb.append(JSON.toJSONString(args[i]));
                } catch (Exception e) {
                    sb.append("[unserializable]");
                }
            }
            sysLog.setParams(sb.length() > 2000 ? sb.substring(0, 2000) : sb.toString());
        }

        sysLog.setExecutionTime(costTime);
        sysLog.setCreateTime(LocalDateTime.now());

        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();
        if (requestAttributes instanceof ServletRequestAttributes attr) {
            HttpServletRequest request = attr.getRequest();
            sysLog.setIp(getIpAddr(request));
        }

        Long userId = UserContext.getUserId();
        if (userId != null) {
            sysLog.setUserId(userId);
            User user = userMapper.selectById(userId);
            if (user != null) {
                sysLog.setUsername(user.getUsername() != null ? user.getUsername() : user.getPhone());
            }
        }

        // 发送到内存队列，异步批量消费
        if (!SysLogConsumer.LOG_QUEUE.offer(sysLog)) {
            log.warn("日志队列已满，丢弃一条日志: {}", sysLog.getOperation());
        }
    }

    private String getIpAddr(HttpServletRequest request) {
        String ip = request.getHeader("x-forwarded-for");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}
