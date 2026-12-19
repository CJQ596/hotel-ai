package com.hotel.system.interceptor;


import com.hotel.system.common.R;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理
 * @ RestControllerAdvice 拦截所有 @RestController 抛出的异常
 * @ Slf4j 日志
 *
 * <p>统一将异常转换为 {@link R} 标准响应体，避免异常堆栈直接暴露给前端：
 * 业务异常透传自定义 code，其余异常统一包装为 HTTP 语义化的 code。</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    public R<Void> invalidInput() {
        return R.error(400, "请检查参数类型和日期格式");
    }

    /**
     * 处理业务异常（由业务代码主动抛出）
     * 直接透传异常中携带的 code 与 message，前端可据此做针对性提示
     *
     * @param e 业务异常
     * @return code 为异常自带业务码的错误响应
     */
    @ExceptionHandler(com.hotel.system.common.BusinessException.class)
    public R<Void> handleBusiness(com.hotel.system.common.BusinessException e) {
        log.warn("业务异常：code={}, message={}", e.getCode(), e.getMessage());
        return R.error(e.getCode(), e.getMessage());
    }

    /**
     * 兜底处理未捕获的系统异常
     * 记录完整堆栈日志，但对外只返回笼统提示，防止泄露内部实现细节
     *
     * @param e 任意未被其他 handler 匹配的异常
     * @return code=500 的错误响应
     */
    @ExceptionHandler(Exception.class)
    public R<Void> handleException(Exception e) {
        log.error("系统全局异常：{}", e.getMessage(), e);
        return R.error(500, "系统繁忙，请稍后再试");
    }

    /**
     * 处理文件上传超过大小限制的异常
     * 例如上传房间图片、头像时超过配置的单文件上限
     *
     * @param e 上传超限异常
     * @return code=413（Payload Too Large）的错误响应
     */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public R<Void> handleMaxUploadSize(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        log.error("文件大小超限：{}", e.getMessage());
        return R.error(413, "文件大小超过限制，单文件最大10MB");
    }

    /**
     * 处理文件未找到异常
     * 常见于读取本地存储/Oss 中已被删除或路径错误的文件
     *
     * @param e 文件未找到异常
     * @return code=404 的错误响应
     */
    @ExceptionHandler(java.io.FileNotFoundException.class)
    public R<Void> handleFileNotFound(java.io.FileNotFoundException e) {
        log.error("文件未找到：{}", e.getMessage());
        return R.error(404, "文件不存在");
    }

    /**
     * 处理 @Valid / @Validated 参数校验失败异常
     * 将所有校验失败字段拼接为 "字段名: 提示信息" 的形式一次性返回
     *
     * @param e 方法参数校验异常
     * @return code=400 的错误响应，message 为聚合后的校验提示
     */
    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public R<Void> handleValidation(org.springframework.web.bind.MethodArgumentNotValidException e) {
        // 收集所有字段错误，拼接为 "字段: 提示; 字段: 提示" 格式
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b).orElse("参数校验失败");
        log.warn("参数校验失败：{}", msg);
        return R.error(400, msg);
    }

    /**
     * 处理缺少必填请求参数的异常
     * 如 @RequestParam(required = true) 参数未传时触发
     *
     * @param e 缺少请求参数异常
     * @return code=400 的错误响应，message 中包含缺失的参数名
     */
    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public R<Void> handleMissingParam(org.springframework.web.bind.MissingServletRequestParameterException e) {
        log.warn("缺少请求参数：{}", e.getMessage());
        return R.error(400, "缺少必要参数：" + e.getParameterName());
    }

    /**
     * 处理接口不存在（404）异常
     * 需开启 spring.mvc.throw-exception-if-no-handler-found 才会以异常形式抛出
     *
     * @param e 无匹配处理器异常
     * @return code=404 的错误响应
     */
    @ExceptionHandler(org.springframework.web.servlet.NoHandlerFoundException.class)
    public R<Void> handleNotFound(org.springframework.web.servlet.NoHandlerFoundException e) {
        log.warn("接口不存在：{}", e.getRequestURL());
        return R.error(404, "接口不存在");
    }
}
