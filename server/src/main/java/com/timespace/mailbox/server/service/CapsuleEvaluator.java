package com.timespace.mailbox.server.service;

import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.util.GeoUtils;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 胶囊解锁条件评估器：统一计算时间达成、地点达成、当前距离、canOpen。
 * 状态机：存储态 status 只有 0/1；“待开启”完全是动态属性 canOpen。
 */
@Component
public class CapsuleEvaluator {

    @Data
    public static class Evaluation {
        private boolean timeReached;
        private long remainingSeconds;
        private boolean locationBased;
        private boolean locationReached;
        private boolean withinRadius;
        private boolean hasLeftSinceCreate;
        private Long currentDistance;
        private Long remainingDistance;
        private int unlockRadius;
        private boolean canOpen;
        private Double rawDistance;

        /** 是否持有可用的当前坐标（用于区分“缺少定位”与“定位已校验但距离不够”）。 */
        private boolean locationAvailable;
    }

    public Evaluation evaluate(Capsule c, ResolvedLocation loc, LocalDateTime now) {
        Evaluation ev = new Evaluation();
        int type = c.getUnlockType() == null ? 1 : c.getUnlockType();
        int radius = c.getUnlockRadius() == null ? 300 : c.getUnlockRadius();
        ev.setUnlockRadius(radius);
        boolean hasLeft = c.getHasLeftSinceCreate() == null || c.getHasLeftSinceCreate() == 1;
        ev.setHasLeftSinceCreate(hasLeft);
        ev.setLocationBased(type == 2 || type == 3);

        boolean timeReached = true;
        long remainingSeconds = 0;
        if (type == 1 || type == 3 || type == 4) {
            LocalDateTime unlockTime = c.getUnlockTime();
            if (unlockTime == null) {
                timeReached = false;
                remainingSeconds = 0;
            } else if (now.isBefore(unlockTime)) {
                timeReached = false;
                long seconds = Duration.between(now, unlockTime).getSeconds();
                remainingSeconds = Math.max(1, seconds);
            }
        }
        ev.setTimeReached(timeReached);
        ev.setRemainingSeconds(remainingSeconds);

        boolean within = false;
        Double raw = null;
        Long currentDistance = null;
        Long remainingDistance = null;
        boolean locationAvailable = false;
        if (ev.isLocationBased() && loc != null && loc.isValid()
                && c.getTargetLat() != null && c.getTargetLng() != null) {
            locationAvailable = true;
            raw = GeoUtils.distanceMeters(loc.getLat(), loc.getLng(), c.getTargetLat(), c.getTargetLng());
            currentDistance = Math.round(raw);
            within = raw <= radius + 1e-9;
            remainingDistance = within ? 0L : Math.max(0L, Math.round(raw - radius));
        }
        ev.setLocationAvailable(locationAvailable);
        ev.setRawDistance(raw);
        ev.setWithinRadius(within);
        ev.setCurrentDistance(currentDistance);
        ev.setRemainingDistance(remainingDistance);

        boolean locationReached = ev.isLocationBased() && within && (type == 3 || hasLeft);
        ev.setLocationReached(locationReached);

        boolean unlocked = c.getStatus() != null && c.getStatus() == 1;
        boolean canOpen;
        if (unlocked) {
            canOpen = true;
        } else {
            canOpen = switch (type) {
                case 1 -> timeReached;
                case 2 -> locationReached;
                case 3 -> timeReached && locationReached;
                case 4 -> timeReached;
                default -> false;
            };
        }
        ev.setCanOpen(canOpen);
        return ev;
    }
}
