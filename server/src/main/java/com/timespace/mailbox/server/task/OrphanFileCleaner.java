package com.timespace.mailbox.server.task;

import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.service.FileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 每晚清理超过 24 小时未绑定的 TEMP 临时上传文件（PRD 6.5）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrphanFileCleaner {

    private final FileService fileService;

    @Scheduled(cron = "${app.file.cleanup-cron:0 0 2 * * ?}")
    public void cleanOrphanTempFiles() {
        LocalDateTime cutoff = TimeUtil.now().minusHours(24);
        int cleaned = fileService.cleanOrphanTempFiles(cutoff);
        if (cleaned > 0) {
            log.info("已清理 {} 个超过 24 小时的 TEMP 临时文件", cleaned);
        }
    }
}
