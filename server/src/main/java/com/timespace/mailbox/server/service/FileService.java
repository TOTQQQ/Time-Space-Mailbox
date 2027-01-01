package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.entity.MediaFile;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.MediaFileMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 附件服务：私有目录存储 + 鉴权文件流 + 绑定管理
 * 防剧透核心：GET /api/files/{fileId} 必须依次通过 Token（拦截器）→ 文件归属 → 关联胶囊 status==1。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    private final MediaFileMapper mediaFileMapper;
    private final CapsuleMapper capsuleMapper;

    @Value("${app.file.storage-path:./data/uploads}")
    private String storagePath;

    private Path root;

    public record FileDownload(byte[] bytes, String mimeType) {
    }

    @PostConstruct
    public void init() {
        root = Paths.get(storagePath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建附件存储目录: " + root, e);
        }
        log.info("附件私有存储目录: {}", root);
    }

    /** 上传图片：校验大小与真实文件头，保存为 TEMP 临时文件。 */
    public Map<String, Object> upload(long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(4001, "请选择要上传的图片");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BizException(4001, "图片大小不能超过 5MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BizException(4001, "图片读取失败，请重试");
        }
        if (bytes.length > MAX_FILE_SIZE) {
            throw new BizException(4001, "图片大小不能超过 5MB");
        }
        String mimeType;
        String extension;
        if (isJpeg(bytes)) {
            mimeType = "image/jpeg";
            extension = "jpg";
        } else if (isPng(bytes)) {
            mimeType = "image/png";
            extension = "png";
        } else if (isWebp(bytes)) {
            mimeType = "image/webp";
            extension = "webp";
        } else {
            throw new BizException(4001, "仅支持 JPG / PNG / WebP 格式的图片");
        }

        String relativePath = userId + "/" + UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path target = resolve(relativePath);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new BizException(5000, "图片保存失败，请稍后重试");
        }

        MediaFile mediaFile = new MediaFile();
        mediaFile.setUserId(userId);
        mediaFile.setStoragePath(relativePath);
        mediaFile.setMimeType(mimeType);
        mediaFile.setFileSize((long) bytes.length);
        mediaFile.setBindStatus(0);
        mediaFile.setCapsuleId(null);
        mediaFile.setCreatedAt(TimeUtil.now());
        try {
            mediaFileMapper.insert(mediaFile);
        } catch (RuntimeException e) {
            deletePhysical(relativePath);
            throw e;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileId", mediaFile.getId());
        return data;
    }

    /**
     * 头像上传：复用胶囊配图的类型/大小校验与私有存储逻辑。
     * 头像不绑定胶囊，但落库后直接标记为已绑定，避免被 TEMP 定时清理误删；
     * 读取仍走 GET /api/files/{fileId}（仅本人可读）。
     */
    public Map<String, Object> uploadAvatar(long userId, MultipartFile file) {
        Map<String, Object> data = upload(userId, file);
        Object fileId = data.get("fileId");
        if (fileId instanceof Long id) {
            mediaFileMapper.update(null, new LambdaUpdateWrapper<MediaFile>()
                    .eq(MediaFile::getId, id)
                    .eq(MediaFile::getUserId, userId)
                    .set(MediaFile::getBindStatus, 1));
        }
        return data;
    }

    /**
     * 鉴权下载：Token（拦截器已校验）→ 文件归属 → 胶囊状态。
     * - 文件不存在或已被清理 → 4040；
     * - 跨账号访问 → 4030；
     * - 已绑定胶囊但胶囊尚未开启 → 4030；
     * - 临时文件（TEMP，尚未绑定胶囊）仅本人可读。
     */
    public FileDownload download(long userId, long fileId) {
        MediaFile mediaFile = mediaFileMapper.selectById(fileId);
        if (mediaFile == null) {
            throw new BizException(4040, "文件不存在或已被清理");
        }
        if (!Objects.equals(mediaFile.getUserId(), userId)) {
            throw new BizException(4030, "无权访问该附件");
        }
        if (mediaFile.getCapsuleId() != null) {
            Capsule capsule = capsuleMapper.selectById(mediaFile.getCapsuleId());
            if (capsule == null) {
                throw new BizException(4040, "文件不存在或已被清理");
            }
            if (!Objects.equals(capsule.getUserId(), userId)) {
                throw new BizException(4030, "无权访问该附件");
            }
            if (capsule.getStatus() == null || capsule.getStatus() != 1) {
                throw new BizException(4030, "附件随胶囊处于封印中，暂不可查看");
            }
        }
        Path path = resolve(mediaFile.getStoragePath());
        if (!Files.exists(path)) {
            throw new BizException(4040, "文件不存在或已被清理");
        }
        try {
            return new FileDownload(Files.readAllBytes(path), mediaFile.getMimeType());
        } catch (IOException e) {
            log.error("读取附件失败: {}", path, e);
            throw new BizException(4040, "文件读取失败，请稍后重试");
        }
    }

    /** 校验图片是否可被当前用户绑定到新胶囊/回信，返回对应记录。 */
    public MediaFile ensureBindable(long userId, Long fileId) {
        if (fileId == null) {
            return null;
        }
        MediaFile mediaFile = mediaFileMapper.selectById(fileId);
        if (mediaFile == null) {
            throw new BizException(4001, "图片不存在或已失效，请重新上传");
        }
        if (!Objects.equals(mediaFile.getUserId(), userId)) {
            throw new BizException(4030, "无权使用该图片");
        }
        if (mediaFile.getBindStatus() != null && mediaFile.getBindStatus() == 1) {
            throw new BizException(4001, "图片已被使用，请重新上传");
        }
        return mediaFile;
    }

    /** 将 TEMP 图片绑定到指定胶囊（创建胶囊 / 发送回信）。 */
    public void bindToCapsule(long userId, Long fileId, long capsuleId) {
        if (fileId == null) {
            return;
        }
        ensureBindable(userId, fileId);
        int updated = mediaFileMapper.update(null, new LambdaUpdateWrapper<MediaFile>()
                .eq(MediaFile::getId, fileId)
                .eq(MediaFile::getUserId, userId)
                .eq(MediaFile::getBindStatus, 0)
                .set(MediaFile::getBindStatus, 1)
                .set(MediaFile::getCapsuleId, capsuleId));
        if (updated == 0) {
            throw new BizException(4001, "图片已被使用，请重新上传");
        }
    }

    /** 删除若干文件记录及磁盘物理文件（销毁胶囊时级联调用）。 */
    public void deleteFilesByIds(Collection<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return;
        }
        for (Long fileId : new LinkedHashSet<>(fileIds)) {
            if (fileId == null) {
                continue;
            }
            MediaFile mediaFile = mediaFileMapper.selectById(fileId);
            if (mediaFile == null) {
                continue;
            }
            mediaFileMapper.deleteById(fileId);
            deletePhysical(mediaFile.getStoragePath());
        }
    }

    /** 删除某用户的全部附件（演示沙盒一键重置时使用）。 */
    public void deleteAllFilesOfUser(long userId) {
        List<MediaFile> files = mediaFileMapper.selectList(new LambdaQueryWrapper<MediaFile>()
                .eq(MediaFile::getUserId, userId));
        for (MediaFile mediaFile : files) {
            mediaFileMapper.deleteById(mediaFile.getId());
            deletePhysical(mediaFile.getStoragePath());
        }
    }

    /** 清理超过 24 小时的 TEMP 孤儿文件，返回清理数量。 */
    public int cleanOrphanTempFiles(LocalDateTime cutoff) {
        List<MediaFile> orphans = mediaFileMapper.selectList(new LambdaQueryWrapper<MediaFile>()
                .eq(MediaFile::getBindStatus, 0)
                .lt(MediaFile::getCreatedAt, cutoff));
        for (MediaFile mediaFile : orphans) {
            mediaFileMapper.deleteById(mediaFile.getId());
            deletePhysical(mediaFile.getStoragePath());
        }
        return orphans.size();
    }

    private void deletePhysical(String relativePath) {
        if (relativePath == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(relativePath));
        } catch (Exception e) {
            log.warn("删除物理文件失败: {}", relativePath, e);
        }
    }

    private Path resolve(String relativePath) {
        Path path = root.resolve(relativePath).normalize();
        if (!path.startsWith(root)) {
            throw new BizException(4001, "非法的文件路径");
        }
        return path;
    }

    private boolean isJpeg(byte[] b) {
        return b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private boolean isPng(byte[] b) {
        return b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
    }

    private boolean isWebp(byte[] b) {
        return b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }
}
