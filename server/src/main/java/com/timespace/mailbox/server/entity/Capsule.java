package com.timespace.mailbox.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("capsules")
public class Capsule {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long parentCapsuleId;

    private String clientRequestId;

    private String title;

    /** 信件正文：status=0 时接口严禁返回 */
    private String content;

    /** 关联 media_files.id：status=0 时接口严禁返回 */
    private Long imageFileId;

    private String moodTag;

    private Integer themeStyle;

    /** 1-固定时间 2-指定地点 3-时间+地点 4-随机盲盒 */
    private Integer unlockType;

    private String randomRangeType;

    /** 目标解锁时间：随机盲盒未解锁前接口严禁返回 */
    private LocalDateTime unlockTime;

    private Double targetLat;

    private Double targetLng;

    private String locationName;
    private String locationAddress;

    private Integer unlockRadius;

    /** 0-创建时已在目标范围内 1-无需离开限制或已离开过 */
    private Integer hasLeftSinceCreate;

    /** 0-封印中 1-已开启 */
    private Integer status;

    /** 0-未确认 1-已确认 */
    private Integer notifiedReady;

    private LocalDateTime createdAt;

    private LocalDateTime unlockedAt;
}
