package com.timespace.mailbox.server.dto;

import lombok.Data;

import java.util.List;

/**
 * 胶囊列表分页结果。除 records 外额外返回三态统计数量，
 * 便于首页筛选标签与顶部统计直接展示（对应 Android CapsuleApi.Page）。
 */
@Data
public class PageResult {
    private Long total;
    private Integer page;
    private Integer size;
    private Long sealedCount;
    private Long readyCount;
    private Long unlockedCount;
    private List<CapsuleSummary> records;
}
