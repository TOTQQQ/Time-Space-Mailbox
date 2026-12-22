package com.timespace.mailbox.server.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理：所有业务响应统一为 HTTP 200 + 业务 code（与 Android 端 ApiResponse 解析一致）。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ApiResponse<Object> handleBiz(BizException e) {
        return ApiResponse.error(e.getCode(), e.getMessage(), e.getData());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ApiResponse<Object> handleUploadSize(MaxUploadSizeExceededException e) {
        return ApiResponse.error(4001, "图片大小不能超过 5MB", null);
    }

    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            MultipartException.class,
            IllegalArgumentException.class
    })
    public ApiResponse<Object> handleBadRequest(Exception e) {
        log.warn("请求参数错误: {}", e.getMessage());
        return ApiResponse.error(4001, "请求参数缺失或格式错误", null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ApiResponse<Object> handleNotFound(NoResourceFoundException e) {
        return ApiResponse.error(4040, "请求的资源不存在", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ApiResponse<Object> handleMethod(HttpRequestMethodNotSupportedException e) {
        return ApiResponse.error(4001, "请求方法不支持", null);
    }

    @ExceptionHandler(Exception.class)
    public ApiResponse<Object> handleUnexpected(Exception e) {
        log.error("服务器内部错误", e);
        return ApiResponse.error(5000, "服务器内部错误，请稍后重试", null);
    }
}
