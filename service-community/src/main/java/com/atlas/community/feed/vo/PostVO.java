package com.atlas.community.feed.vo;

import java.time.LocalDateTime;

/**
 * A post as one viewer sees it. {@code status}, {@code hiddenReason} and {@code hideNote} matter only to
 * its author and staff (others never get hidden posts); {@code reports} is filled only for staff.
 */
public record PostVO(Long id, String spaceKey, String authorName, boolean staff, boolean mine, String body,
                     DrinkCardVO drink, long likes, boolean liked, long comments, String status,
                     String hiddenReason, String hideNote, long reports, LocalDateTime createTime) {
}
