package com.timespace.mailbox.server.dto;

import lombok.Data;

import java.util.List;

@Data
public class TimelineGroup {
    private Integer year;
    private List<TimelineEvent> events;
}
