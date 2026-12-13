package com.atlas.user.vo;

import java.time.LocalDateTime;

/**
 * One line of the beans history.
 *
 * @param ref the order number (EARN), WELCOME (BONUS) or the reward code (REDEEM)
 */
public record BeanEntryVO(String kind, int beans, String ref, LocalDateTime time) {
}
