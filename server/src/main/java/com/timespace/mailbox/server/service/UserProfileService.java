package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.dto.ChangePasswordRequest;
import com.timespace.mailbox.server.dto.UpdateProfileRequest;
import com.timespace.mailbox.server.dto.UserProfileResponse;
import com.timespace.mailbox.server.entity.User;
import com.timespace.mailbox.server.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * 个人中心服务：资料与偏好读写、头像上传、密码修改。
 * 密码沿用注册/登录的 BCrypt 编码方式（PasswordEncoder）。
 */
@Service
@RequiredArgsConstructor
public class UserProfileService {

    private static final int SKIN_MIN = 1;
    private static final int SKIN_MAX = 81;

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final FileService fileService;

    public UserProfileResponse profile(long userId) {
        return toProfile(requireUser(userId));
    }

    /** 局部更新：请求体字段为 null 表示不修改；返回与 GET 一致的资料结构。 */
    @Transactional
    public UserProfileResponse updateProfile(long userId, UpdateProfileRequest req) {
        if (req == null) {
            throw new BizException(4001, "请求体不能为空");
        }
        requireUser(userId);
        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<User>().eq(User::getId, userId);
        boolean changed = false;

        if (req.getNickname() != null) {
            String nickname = req.getNickname().trim();
            if (nickname.length() < 2 || nickname.length() > 16) {
                throw new BizException(4001, "昵称需为 2~16 个字符");
            }
            update.set(User::getNickname, nickname);
            changed = true;
        }
        if (req.getSignature() != null) {
            String signature = req.getSignature().trim();
            if (signature.length() > 50) {
                throw new BizException(4001, "个性签名不能超过 50 个字符");
            }
            update.set(User::getSignature, signature.isEmpty() ? null : signature);
            changed = true;
        }
        if (req.getBirthday() != null) {
            String raw = req.getBirthday().trim();
            if (raw.isEmpty()) {
                update.set(User::getBirthday, null);
            } else {
                LocalDate birthday = TimeUtil.parseDate(raw, "生日");
                if (birthday.isAfter(LocalDate.now(TimeUtil.ZONE))) {
                    throw new BizException(4001, "生日不能晚于今天");
                }
                update.set(User::getBirthday, birthday);
            }
            changed = true;
        }
        if (req.getDefaultCapsuleSkin() != null) {
            update.set(User::getDefaultCapsuleSkin, checkSkin(req.getDefaultCapsuleSkin()));
            changed = true;
        }
        if (req.getDefaultLetterSkin() != null) {
            update.set(User::getDefaultLetterSkin, checkSkin(req.getDefaultLetterSkin()));
            changed = true;
        }
        if (req.getAnimationEnabled() != null) {
            update.set(User::getAnimationEnabled, toFlag(req.getAnimationEnabled()));
            changed = true;
        }
        if (req.getRemindEnabled() != null) {
            update.set(User::getRemindEnabled, toFlag(req.getRemindEnabled()));
            changed = true;
        }
        if (changed) {
            userMapper.update(null, update);
        }
        return profile(userId);
    }

    /** 头像上传：复用附件私有存储与图片校验，把新 fileId 写回 users.avatar_file_id。 */
    @Transactional
    public Map<String, Object> uploadAvatar(long userId, MultipartFile file) {
        User user = requireUser(userId);
        Long previous = user.getAvatarFileId();
        Map<String, Object> data = fileService.uploadAvatar(userId, file);
        Object fileId = data.get("fileId");
        if (!(fileId instanceof Long newFileId)) {
            throw new BizException(5000, "头像保存失败，请稍后重试");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getAvatarFileId, newFileId));
        if (previous != null && !previous.equals(newFileId)) {
            fileService.deleteFilesByIds(List.of(previous));
        }
        return data;
    }

    @Transactional
    public void changePassword(long userId, ChangePasswordRequest req) {
        if (req == null) {
            throw new BizException(4001, "请求体不能为空");
        }
        String oldPassword = req.getOldPassword() == null ? "" : req.getOldPassword();
        String newPassword = req.getNewPassword() == null ? "" : req.getNewPassword();
        if (oldPassword.isEmpty() || newPassword.isEmpty()) {
            throw new BizException(4001, "原密码和新密码不能为空");
        }
        User user = requireUser(userId);
        if (!passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new BizException(4010, "原密码不正确");
        }
        if (newPassword.length() < 6 || newPassword.length() > 20) {
            throw new BizException(4001, "新密码长度需为 6~20 个字符");
        }
        if (newPassword.equals(oldPassword)) {
            throw new BizException(4001, "新密码不能与原密码相同");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getPasswordHash, passwordEncoder.encode(newPassword)));
    }

    private User requireUser(long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(4010, "未登录或登录状态已失效，请重新登录");
        }
        return user;
    }

    private int checkSkin(Integer skin) {
        if (skin < SKIN_MIN || skin > SKIN_MAX) {
            throw new BizException(4001, "默认皮肤取值需在 1~81 之间");
        }
        return skin;
    }

    private int toFlag(Boolean enabled) {
        return Boolean.TRUE.equals(enabled) ? 1 : 0;
    }

    private UserProfileResponse toProfile(User user) {
        UserProfileResponse response = new UserProfileResponse();
        response.setUserId(user.getId());
        response.setUsername(user.getUsername());
        response.setNickname(user.getNickname());
        response.setSignature(user.getSignature());
        response.setBirthday(TimeUtil.formatDate(user.getBirthday()));
        response.setAvatarFileId(user.getAvatarFileId());
        response.setDefaultCapsuleSkin(user.getDefaultCapsuleSkin() == null ? 1 : user.getDefaultCapsuleSkin());
        response.setDefaultLetterSkin(user.getDefaultLetterSkin() == null ? 1 : user.getDefaultLetterSkin());
        response.setAnimationEnabled(user.getAnimationEnabled() == null || user.getAnimationEnabled() == 1);
        response.setRemindEnabled(user.getRemindEnabled() == null || user.getRemindEnabled() == 1);
        response.setCreatedAt(TimeUtil.format(user.getCreatedAt()));
        response.setDaysSinceJoin(daysSinceJoin(user.getCreatedAt()));
        return response;
    }

    /** 加入天数：注册当天为第 1 天，下限 1。 */
    private int daysSinceJoin(LocalDateTime createdAt) {
        if (createdAt == null) {
            return 1;
        }
        long days = ChronoUnit.DAYS.between(createdAt.toLocalDate(), LocalDate.now(TimeUtil.ZONE)) + 1;
        return (int) Math.max(days, 1);
    }
}
