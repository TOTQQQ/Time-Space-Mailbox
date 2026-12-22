package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.dto.TimelineEvent;
import com.timespace.mailbox.server.dto.TimelineGroup;
import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.entity.CapsuleReply;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.CapsuleReplyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 成长时光轴：仅收录 status == 1 的已开启胶囊产生的 CREATE / UNLOCK / REPLY 事件，
 * 按事件发生年份倒序分组，同一年份内按事件时间倒序（PRD 6.4、AC-013）。
 */
@Service
@RequiredArgsConstructor
public class TimelineService {

    private static final int SNIPPET_LENGTH = 40;

    private final CapsuleMapper capsuleMapper;
    private final CapsuleReplyMapper replyMapper;

    private static final class EventRecord {
        private final TimelineEvent event;
        private final LocalDateTime time;
        private final int seq;

        private EventRecord(TimelineEvent event, LocalDateTime time, int seq) {
            this.event = event;
            this.time = time;
            this.seq = seq;
        }
    }

    public List<TimelineGroup> timeline(long userId, int page, int size) {
        int p = Math.max(page, 1);
        int s = size <= 0 ? 20 : Math.min(size, 100);

        List<Capsule> capsules = capsuleMapper.selectList(new LambdaQueryWrapper<Capsule>()
                .eq(Capsule::getUserId, userId)
                .eq(Capsule::getStatus, 1));
        if (capsules.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> capsuleIds = capsules.stream().map(Capsule::getId).toList();
        List<CapsuleReply> replies = replyMapper.selectList(new LambdaQueryWrapper<CapsuleReply>()
                .eq(CapsuleReply::getUserId, userId)
                .in(CapsuleReply::getCapsuleId, capsuleIds));
        Map<Long, List<CapsuleReply>> replyMap = new HashMap<>();
        for (CapsuleReply reply : replies) {
            replyMap.computeIfAbsent(reply.getCapsuleId(), key -> new ArrayList<>()).add(reply);
        }

        List<EventRecord> records = new ArrayList<>();
        int seq = 0;
        for (Capsule capsule : capsules) {
            if (capsule.getCreatedAt() != null) {
                records.add(new EventRecord(event(capsule, "CREATE", "封存记忆：" + capsule.getTitle(),
                        truncate(capsule.getContent()), capsule.getImageFileId(), capsule.getCreatedAt()),
                        capsule.getCreatedAt(), seq++));
            }
            if (capsule.getUnlockedAt() != null) {
                records.add(new EventRecord(event(capsule, "UNLOCK", "开启来信：" + capsule.getTitle(),
                        null, null, capsule.getUnlockedAt()), capsule.getUnlockedAt(), seq++));
            }
            for (CapsuleReply reply : replyMap.getOrDefault(capsule.getId(), List.of())) {
                if (reply.getCreatedAt() != null) {
                    records.add(new EventRecord(event(capsule, "REPLY", "给过去的自己回信",
                            truncate(reply.getReplyContent()), reply.getCompareImageFileId(), reply.getCreatedAt()),
                            reply.getCreatedAt(), seq++));
                }
            }
        }

        TreeMap<Integer, List<EventRecord>> grouped = new TreeMap<>(Comparator.reverseOrder());
        for (EventRecord record : records) {
            grouped.computeIfAbsent(record.time.getYear(), key -> new ArrayList<>()).add(record);
        }
        List<TimelineGroup> groups = new ArrayList<>();
        for (Map.Entry<Integer, List<EventRecord>> entry : grouped.entrySet()) {
            List<EventRecord> list = entry.getValue();
            list.sort((left, right) -> {
                int cmp = right.time.compareTo(left.time);
                if (cmp != 0) {
                    return cmp;
                }
                long leftId = left.event.getCapsuleId() == null ? 0 : left.event.getCapsuleId();
                long rightId = right.event.getCapsuleId() == null ? 0 : right.event.getCapsuleId();
                cmp = Long.compare(rightId, leftId);
                if (cmp != 0) {
                    return cmp;
                }
                return Integer.compare(left.seq, right.seq);
            });
            TimelineGroup group = new TimelineGroup();
            group.setYear(entry.getKey());
            group.setEvents(list.stream().map(record -> record.event).toList());
            groups.add(group);
        }

        int total = groups.size();
        int from = (int) Math.min((long) (p - 1) * s, total);
        int to = Math.min(from + s, total);
        return new ArrayList<>(groups.subList(from, to));
    }

    private TimelineEvent event(Capsule capsule, String type, String title, String snippet,
                                Long imageFileId, LocalDateTime eventTime) {
        TimelineEvent event = new TimelineEvent();
        event.setCapsuleId(capsule.getId());
        event.setEventType(type);
        event.setTitle(title);
        event.setSnippet(snippet);
        event.setImageFileId(imageFileId);
        event.setEventTime(TimeUtil.format(eventTime));
        return event;
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        String flat = text.replaceAll("\\s+", " ").trim();
        if (flat.length() <= SNIPPET_LENGTH) {
            return flat;
        }
        return flat.substring(0, SNIPPET_LENGTH) + "…";
    }
}
