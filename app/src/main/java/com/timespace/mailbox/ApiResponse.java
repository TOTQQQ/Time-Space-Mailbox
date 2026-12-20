package com.timespace.mailbox;

public final class ApiResponse<T> {
    public int code;
    public String message;
    public T data;
    public boolean isSuccess() { return code == 200; }
}
