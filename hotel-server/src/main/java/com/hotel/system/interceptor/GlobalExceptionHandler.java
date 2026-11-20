package com.hotel.system.interceptor;


import com.hotel.system.common.R;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理
 * @ RestControllerAdvice 拦截所有 @RestController 抛出的异常
 * @ Slf4j 日志
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(com.hotel.system.common.BusinessException.class)
    public R<Void> handleBusiness(com.hotel.system.common.BusinessException e) {
        log.warn("业务异常：code={}, message={}", e.getCode(), e.getMessage());
        return R.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public R<Void> handleException(Exception e) {
        log.error("系统全局异常：{}", e.getMessage(), e);
        return R.error(500, "系统繁忙，请稍后再试");
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public R<Void> handleMaxUploadSize(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        log.error("文件大小超限：{}", e.getMessage());
        return R.error(413, "文件大小超过限制，单文件最大10MB");
    }

    @ExceptionHandler(java.io.FileNotFoundException.class)
    public R<Void> handleFileNotFound(java.io.FileNotFoundException e) {
        log.error("文件未找到：{}", e.getMessage());
        return R.error(404, "文件不存在");
    }

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public R<Void> handleValidation(org.springframework.web.bind.MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b).orElse("参数校验失败");
        log.warn("参数校验失败：{}", msg);
        return R.error(400, msg);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public R<Void> handleMissingParam(org.springframework.web.bind.MissingServletRequestParameterException e) {
        log.warn("缺少请求参数：{}", e.getMessage());
        return R.error(400, "缺少必要参数：" + e.getParameterName());
    }

    @ExceptionHandler(org.springframework.web.servlet.NoHandlerFoundException.class)
    public R<Void> handleNotFound(org.springframework.web.servlet.NoHandlerFoundException e) {
        log.warn("接口不存在：{}", e.getRequestURL());
        return R.error(404, "接口不存在");
    }
}
