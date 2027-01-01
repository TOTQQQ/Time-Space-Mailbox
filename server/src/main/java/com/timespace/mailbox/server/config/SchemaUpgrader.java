package com.timespace.mailbox.server.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 增量表结构升级：users 表新增的个人中心字段。
 * schema.sql 不支持 ADD COLUMN IF NOT EXISTS，故启动时先查 information_schema.COLUMNS，
 * 缺哪列补哪列（幂等、只做 ADD COLUMN，不 drop / truncate 任何已有表）。
 * 必须早于其它启动任务（如演示数据初始化）执行。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class SchemaUpgrader implements CommandLineRunner {

    private record ColumnDefinition(String column, String ddl) {
    }

    private static final List<ColumnDefinition> USERS_COLUMNS = List.of(
            new ColumnDefinition("nickname",
                    "ALTER TABLE users ADD COLUMN nickname VARCHAR(32) NULL COMMENT '昵称（可选，为空时客户端回落到username展示）'"),
            new ColumnDefinition("signature",
                    "ALTER TABLE users ADD COLUMN signature VARCHAR(120) NULL COMMENT '个性签名（最多50字）'"),
            new ColumnDefinition("avatar_file_id",
                    "ALTER TABLE users ADD COLUMN avatar_file_id BIGINT NULL COMMENT '头像 media_files.id（仅本人可读）'"),
            new ColumnDefinition("default_capsule_skin",
                    "ALTER TABLE users ADD COLUMN default_capsule_skin INT NOT NULL DEFAULT 1 COMMENT '默认胶囊皮肤 1-81'"),
            new ColumnDefinition("default_letter_skin",
                    "ALTER TABLE users ADD COLUMN default_letter_skin INT NOT NULL DEFAULT 1 COMMENT '默认信纸皮肤 1-81'"),
            new ColumnDefinition("animation_enabled",
                    "ALTER TABLE users ADD COLUMN animation_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否开启动效: 0否 1是'"),
            new ColumnDefinition("remind_enabled",
                    "ALTER TABLE users ADD COLUMN remind_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否开启提醒: 0否 1是'")
    );

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        List<String> added = new ArrayList<>();
        for (ColumnDefinition definition : USERS_COLUMNS) {
            if (columnExists(definition.column())) {
                continue;
            }
            try {
                jdbcTemplate.execute(definition.ddl());
                added.add(definition.column());
            } catch (DataAccessException e) {
                // 并发启动或多实例场景下可能已被其它实例补齐，重新确认后再决定是否放行
                if (!columnExists(definition.column())) {
                    throw new IllegalStateException("users 表字段升级失败: " + definition.column(), e);
                }
            }
        }
        if (added.isEmpty()) {
            log.info("users 表结构已是最新，无需升级");
        } else {
            log.info("users 表结构升级完成，本次新增列: {}", String.join(", ", added));
        }
    }

    private boolean columnExists(String column) {
        List<String> columns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.COLUMNS "
                        + "WHERE table_schema = DATABASE() AND table_name = 'users'",
                String.class);
        Set<String> names = new HashSet<>();
        for (String name : columns) {
            if (name != null) {
                names.add(name.toLowerCase(Locale.ROOT));
            }
        }
        return names.contains(column.toLowerCase(Locale.ROOT));
    }
}
