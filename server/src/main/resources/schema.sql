-- 《时空信箱》MySQL 8.0 建库建表脚本（与 PRD v2.1.1 第 9.1 节 DDL 保持一致）
-- 服务端启动时自动执行；所有表使用 IF NOT EXISTS，可重复执行。

CREATE DATABASE IF NOT EXISTS time_mailbox DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE time_mailbox;

CREATE TABLE IF NOT EXISTS users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE COMMENT '用户名',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt加密密码',
    nickname VARCHAR(32) NULL COMMENT '昵称（可选，为空时客户端回落到username展示）',
    signature VARCHAR(120) NULL COMMENT '个性签名（最多50字）',
    birthday DATE NULL COMMENT '用户生日（用于生日盲盒）',
    avatar_file_id BIGINT NULL COMMENT '头像 media_files.id（仅本人可读）',
    default_capsule_skin INT NOT NULL DEFAULT 1 COMMENT '默认胶囊皮肤 1-81',
    default_letter_skin INT NOT NULL DEFAULT 1 COMMENT '默认信纸皮肤 1-81',
    animation_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否开启动效: 0否 1是',
    remind_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否开启提醒: 0否 1是',
    is_demo_account TINYINT NOT NULL DEFAULT 0 COMMENT '是否专用演示账号: 0否 1是',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS media_files (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '上传者ID',
    storage_path VARCHAR(255) NOT NULL COMMENT '服务器磁盘相对路径',
    mime_type VARCHAR(50) NOT NULL COMMENT '如 image/jpeg',
    file_size BIGINT NOT NULL COMMENT '字节数',
    bind_status TINYINT NOT NULL DEFAULT 0 COMMENT '0-临时未绑定(TEMP) 1-已绑定(BOUND)',
    capsule_id BIGINT NULL COMMENT '关联胶囊ID（用于鉴权与防剧透校验）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_user_temp (user_id, bind_status, created_at),
    INDEX idx_capsule (capsule_id),
    CONSTRAINT fk_file_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS capsules (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '所属用户ID',
    parent_capsule_id BIGINT NULL COMMENT '前驱胶囊ID（父删除时置NULL）',
    client_request_id VARCHAR(64) NOT NULL COMMENT '客户端幂等请求ID（必填）',
    title VARCHAR(100) NOT NULL COMMENT '胶囊标题',
    content TEXT NOT NULL COMMENT '信件正文（未解锁前接口严禁返回）',
    image_file_id BIGINT NULL COMMENT '关联media_files.id（未解锁前严禁返回）',
    mood_tag VARCHAR(20) NOT NULL DEFAULT '期许' COMMENT '心情标签',
    theme_style TINYINT NOT NULL DEFAULT 1 COMMENT '信物组合 1-81：九款胶囊和信封，1-9 为同款组合',
    unlock_type TINYINT NOT NULL COMMENT '1-固定时间 2-指定地点 3-时间+地点 4-随机盲盒',
    random_range_type VARCHAR(30) NULL COMMENT 'RANDOM_30_DAYS/RANDOM_180_DAYS/RANDOM_365_DAYS/RANDOM_BIRTHDAY',
    unlock_time DATETIME NULL COMMENT '目标解锁时间（盲盒未解锁前接口严禁返回）',
    target_lat DOUBLE NULL COMMENT '目标纬度(GCJ-02)',
    target_lng DOUBLE NULL COMMENT '目标经度(GCJ-02)',
    location_address VARCHAR(512) NULL,
    location_name VARCHAR(120) NULL COMMENT '目标地点名称',
    unlock_radius INT NOT NULL DEFAULT 300 COMMENT '解锁半径: 100/300/500米',
    has_left_since_create TINYINT NOT NULL DEFAULT 1 COMMENT '创建时在范围内置0，离开一次置1',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0-封印中(SEALED) 1-已开启(UNLOCKED)',
    notified_ready TINYINT NOT NULL DEFAULT 0 COMMENT '通知ACK确认标记: 0未确认 1已确认',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '封存时间',
    unlocked_at DATETIME NULL COMMENT '实际首次开启时间',
    UNIQUE KEY uk_user_req (user_id, client_request_id),
    INDEX idx_user_status (user_id, status),
    INDEX idx_parent (parent_capsule_id),
    CONSTRAINT fk_capsule_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS capsule_replies (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    capsule_id BIGINT NOT NULL COMMENT '关联已开启胶囊ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    client_request_id VARCHAR(64) NOT NULL COMMENT '客户端幂等请求ID（必填）',
    reply_content TEXT NOT NULL COMMENT '回信内容',
    compare_image_file_id BIGINT NULL COMMENT '可选现在对比照media_files.id',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '回信时间',
    UNIQUE KEY uk_reply_user_req (user_id, client_request_id),
    INDEX idx_capsule_time (capsule_id, created_at),
    CONSTRAINT fk_reply_capsule FOREIGN KEY (capsule_id) REFERENCES capsules(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS demo_sessions (
    user_id BIGINT PRIMARY KEY COMMENT '演示账号ID',
    time_offset_seconds BIGINT NOT NULL DEFAULT 0 COMMENT '模拟时间偏移量(秒)',
    mock_lat DOUBLE NULL COMMENT '模拟当前纬度',
    mock_lng DOUBLE NULL COMMENT '模拟当前经度',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_demo_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET @address_ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'capsules' AND column_name = 'location_address'), 'SELECT 1', 'ALTER TABLE capsules ADD COLUMN location_address VARCHAR(512) NULL');
PREPARE address_stmt FROM @address_ddl;
EXECUTE address_stmt;
DEALLOCATE PREPARE address_stmt;
