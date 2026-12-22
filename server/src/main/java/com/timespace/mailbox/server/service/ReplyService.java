package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.dto.CreateReplyRequest;
import com.timespace.mailbox.server.dto.ReplyItem;
import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.entity.CapsuleReply;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.CapsuleReplyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * 回信服务：仅已开启胶囊可回信，(user_id, client_request_id) 唯一约束保证幂等防重。
 */
@Service
@RequiredArgsConstructor
public class ReplyService {

    private final CapsuleMapper capsuleMapper;
    private final CapsuleReplyMapper replyMapper;
    private final DemoService demoService;
    private final FileService fileService;

    @Transactional
    public ReplyItem post(long userId, long capsuleId, CreateReplyRequest req) {
        Capsule capsule = capsuleMapper.selectById(capsuleId);
        if (capsule == null) {
            throw new BizException(4040, "胶囊不存在或已销毁");
        }
        if (!Objects.equals(capsule.getUserId(), userId)) {
            throw new BizException(4030, "无权访问该胶囊");
        }
        if (capsule.getStatus() == null || capsule.getStatus() != 1) {
            throw new BizException(4090, "仅已开启的胶囊可以回信");
        }
        if (req == null) {
            throw new BizException(4001, "请求体不能为空");
        }
        String clientRequestId = req.getClientRequestId() == null ? "" : req.getClientRequestId().trim();
        if (clientRequestId.isEmpty() || clientRequestId.length() > 64) {
            throw new BizException(4001, "clientRequestId 不能为空且长度不超过 64 位");
        }
        String content = req.getReplyContent();
        if (content == null || content.trim().isEmpty()) {
            throw new BizException(4001, "回信内容不能为空");
        }
        if (content.length() > 2000) {
            throw new BizException(4001, "回信内容长度不能超过 2000 个字符");
        }

        CapsuleReply existing = findExisting(userId, clientRequestId);
        if (existing != null) {
            return toItem(existing);
        }
        if (req.getCompareImageFileId() != null) {
            fileService.ensureBindable(userId, req.getCompareImageFileId());
        }

        CapsuleReply reply = new CapsuleReply();
        reply.setCapsuleId(capsuleId);
        reply.setUserId(userId);
        reply.setClientRequestId(clientRequestId);
        reply.setReplyContent(content);
        reply.setCompareImageFileId(req.getCompareImageFileId());
        reply.setCreatedAt(demoService.effectiveNow(userId));
        try {
            replyMapper.insert(reply);
        } catch (DuplicateKeyException e) {
            CapsuleReply duplicated = findExisting(userId, clientRequestId);
            if (duplicated != null) {
                return toItem(duplicated);
            }
            throw new BizException(4090, "回信重复提交，请刷新后重试");
        }
        if (req.getCompareImageFileId() != null) {
            fileService.bindToCapsule(userId, req.getCompareImageFileId(), capsuleId);
        }
        return toItem(reply);
    }

    private CapsuleReply findExisting(long userId, String clientRequestId) {
        return replyMapper.selectOne(new LambdaQueryWrapper<CapsuleReply>()
                .eq(CapsuleReply::getUserId, userId)
                .eq(CapsuleReply::getClientRequestId, clientRequestId));
    }

    private ReplyItem toItem(CapsuleReply reply) {
        ReplyItem item = new ReplyItem();
        item.setId(reply.getId());
        item.setReplyContent(reply.getReplyContent());
        item.setCreatedAt(TimeUtil.format(reply.getCreatedAt()));
        item.setCompareImageFileId(reply.getCompareImageFileId());
        return item;
    }
}
