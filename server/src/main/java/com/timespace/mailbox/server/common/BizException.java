package com.timespace.mailbox.server.common;

import lombok.Getter;

/**
 * 业务异常：携带 PRD 10.1 定义的业务状态码与可选 data。
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;
    private final Object data;

    public BizException(int code, String message) {
        this(code, message, null);
    }

    public BizException(int code, String message, Object data) {
        super(message);
        this.code = code;
        this.data = data;
    }
}
