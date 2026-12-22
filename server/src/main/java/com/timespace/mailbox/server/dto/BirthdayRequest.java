package com.timespace.mailbox.server.dto;

import lombok.Data;

@Data
public class BirthdayRequest {
    /** yyyy-MM-dd */
    private String birthday;
}
