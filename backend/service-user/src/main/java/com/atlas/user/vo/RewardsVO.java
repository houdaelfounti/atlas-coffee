package com.atlas.user.vo;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Everything the Rewards page shows. For a customer who has not joined, member is false, the numbers
 * are 0 and the catalogue and rules are still there to explain the programme.
 *
 * @param qualifyingBeans beans earned from orders in the last qualifyingDays (decides the level)
 * @param earnPercent     100 at Green, 120 at Gold: beans per 100 yuan paid
 */
public record RewardsVO(boolean member, int beans, String level, int qualifyingBeans, int goldThreshold,
                        int beansToGold, int earnPercent, int goldEarnPercent, int welcomeBonus,
                        int qualifyingDays, LocalDateTime joinTime, List<RewardVO> rewards,
                        List<BeanEntryVO> history) {
}
