package com.atlas.user.service.impl;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.CouponDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.user.config.RewardsProperties;
import com.atlas.user.config.RewardsProperties.Reward;
import com.atlas.user.entity.BeanEntry;
import com.atlas.user.entity.Member;
import com.atlas.user.entity.User;
import com.atlas.user.mapper.BeanEntryMapper;
import com.atlas.user.mapper.MemberMapper;
import com.atlas.user.mapper.UserMapper;
import com.atlas.user.rewards.MemberLevel;
import com.atlas.user.rewards.RewardsRules;
import com.atlas.user.service.CouponService;
import com.atlas.user.service.RewardsService;
import com.atlas.user.vo.BeanEntryVO;
import com.atlas.user.vo.RedeemVO;
import com.atlas.user.vo.RewardVO;
import com.atlas.user.vo.RewardsVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.atlas.user.entity.BeanEntry.*;

/**
 * Beans, the member row and the coupons all live in service-user's own database, so every change is a
 * local transaction: spending beans and creating the coupon succeed or fail together, with no
 * compensation needed. Each change first writes a ledger row whose (kind, ref_no) is unique; a repeated
 * request hits that key and returns the first result instead of changing the balance again (BR-12 style).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RewardsServiceImpl implements RewardsService {

    private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9-]{1,40}");
    private static final Pattern GIFT_REF = Pattern.compile("[A-Za-z0-9:_-]{1,80}");
    /** Event boosts service-user accepts: 100 (none) to 500 (five times the beans). */
    private static final int MAX_BOOST = 500;
    private static final String CUSTOMER = "CUSTOMER";
    private static final String FROZEN = "FROZEN";

    private final MemberMapper memberMapper;
    private final BeanEntryMapper ledger;
    private final UserMapper userMapper;
    private final CouponService couponService;
    private final RewardsProperties properties;
    private final RewardsRules rules;
    private final TransactionTemplate tx;

    // ---------------------------------------------------------------- customer

    @Override
    public RewardsVO status(Long userId) {
        List<RewardVO> catalogue = properties.getCatalogue().stream()
                .map(r -> new RewardVO(r.getCode(), new LocalizedText(r.getNameEn(), r.getNameZh()), r.getCost(),
                        r.getDiscount(), r.getMinSpend(), r.getValidDays()))
                .toList();
        int goldPercent = rules.earnPercent(MemberLevel.GOLD);
        Member member = memberMapper.selectById(userId);
        if (member == null) {
            return new RewardsVO(false, 0, null, 0, properties.getGoldThreshold(), properties.getGoldThreshold(),
                    100, goldPercent, properties.getWelcomeBonus(), properties.getQualifyingDays(), null,
                    catalogue, List.of());
        }
        int qualifying = qualifyingBeans(userId);
        MemberLevel level = rules.level(qualifying);
        List<BeanEntryVO> history = ledger.selectList(new LambdaQueryWrapper<BeanEntry>()
                        .eq(BeanEntry::getUserId, userId)
                        .orderByDesc(BeanEntry::getCreateTime)
                        .orderByDesc(BeanEntry::getId)
                        .last("LIMIT " + properties.getHistorySize()))
                .stream()
                .map(e -> new BeanEntryVO(e.getKind(), e.getBeans(), e.getNote(), e.getCreateTime()))
                .toList();
        return new RewardsVO(true, member.getBeans(), level.name(), qualifying, properties.getGoldThreshold(),
                rules.beansToGold(qualifying), rules.earnPercent(level), goldPercent, properties.getWelcomeBonus(),
                properties.getQualifyingDays(), member.getJoinTime(), catalogue, history);
    }

    @Override
    public RewardsVO join(Long userId) {
        requireActiveCustomer(userId);
        if (memberMapper.selectById(userId) == null) {
            int bonus = properties.getWelcomeBonus();
            try {
                tx.executeWithoutResult(status -> {
                    LocalDateTime now = LocalDateTime.now();
                    Member member = new Member();
                    member.setUserId(userId);
                    member.setBeans(0);
                    member.setLifetimeBeans(0);
                    member.setJoinTime(now);
                    member.setUpdateTime(now);
                    memberMapper.insert(member);
                    if (bonus > 0) {
                        ledger.insert(entry(userId, BONUS, bonus, "welcome:" + userId, "WELCOME", now));
                        memberMapper.addBeans(userId, bonus, now);
                    }
                });
                log.info("User {} joined Atlas Rewards (+{} welcome beans)", userId, bonus);
            } catch (DuplicateKeyException e) {
                // Two clicks at the same moment: the other one joined, which is all that was asked.
                log.info("User {} was already joining Atlas Rewards", userId);
            }
        }
        return status(userId);
    }

    @Override
    public RedeemVO redeem(Long userId, String rewardCode, String requestId) {
        Reward reward = properties.reward(rewardCode)
                .orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "Unknown reward " + rewardCode));
        if (StringUtils.hasText(requestId) && !REQUEST_ID.matcher(requestId).matches()) {
            throw new BizException(ResultCode.BAD_REQUEST, "requestId must be 1 to 40 letters, digits or dashes");
        }
        requireActiveCustomer(userId);
        if (memberMapper.selectById(userId) == null) {
            throw new BizException(ResultCode.NOT_A_MEMBER);
        }
        String ref = "redeem:" + userId + ":" + (StringUtils.hasText(requestId) ? requestId : UUID.randomUUID());
        BeanEntry done = find(REDEEM, ref);
        if (done != null) {
            return replayRedeem(done);
        }
        try {
            CouponDTO coupon = tx.execute(status -> {
                LocalDateTime now = LocalDateTime.now();
                // The ledger row comes first: it claims the request id, so a repeat stops here.
                BeanEntry entry = entry(userId, REDEEM, -reward.getCost(), ref, reward.getCode(), now);
                ledger.insert(entry);
                if (memberMapper.spendBeans(userId, reward.getCost(), now) == 0) {
                    throw new BizException(ResultCode.INSUFFICIENT_BEANS,
                            reward.getCode() + " needs " + reward.getCost() + " beans");
                }
                // Valid until the end of the last day, like a printed voucher.
                LocalDateTime expires = LocalDate.now().plusDays(reward.getValidDays()).atTime(LocalTime.MAX)
                        .withNano(0);
                CouponDTO issued = couponService.issue(userId, reward.getCode(), reward.getDiscount(),
                        reward.getMinSpend(), expires);
                entry.setCouponId(issued.getId());
                ledger.updateById(entry);
                return issued;
            });
            int left = memberMapper.selectById(userId).getBeans();
            log.info("User {} redeemed {} beans for {} (coupon {}, {} beans left)", userId, reward.getCost(),
                    reward.getCode(), coupon.getId(), left);
            return new RedeemVO(coupon, left);
        } catch (DuplicateKeyException e) {
            BeanEntry again = find(REDEEM, ref);
            if (again == null) {
                throw e;
            }
            return replayRedeem(again);
        }
    }

    // ---------------------------------------------------------------- internal (service-order)

    @Override
    public BeansEarnedDTO earn(Long userId, String orderNo, BigDecimal paidAmount, int boostPercent) {
        if (paidAmount == null || paidAmount.signum() < 0) {
            throw new BizException(ResultCode.BAD_REQUEST, "amount must not be negative");
        }
        if (boostPercent < 100 || boostPercent > MAX_BOOST) {
            throw new BizException(ResultCode.BAD_REQUEST, "boost must be between 100 and " + MAX_BOOST);
        }
        if (memberMapper.selectById(userId) == null) {
            return BeansEarnedDTO.notMember();
        }
        BeanEntry done = find(EARN, orderNo);
        if (done != null) {
            return new BeansEarnedDTO(true, done.getBeans(), currentLevel(userId).name());
        }
        // The level before this order decides its rate.
        MemberLevel level = currentLevel(userId);
        int beans = rules.beansFor(paidAmount, level, boostPercent);
        if (beans == 0) {
            return new BeansEarnedDTO(true, 0, level.name());
        }
        try {
            tx.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now();
                ledger.insert(entry(userId, EARN, beans, orderNo, orderNo, now));
                memberMapper.addBeans(userId, beans, now);
            });
        } catch (DuplicateKeyException e) {
            // A retry raced the first call and lost: the order is credited once, report that.
            BeanEntry again = find(EARN, orderNo);
            if (again == null) {
                throw e;
            }
            return new BeansEarnedDTO(true, again.getBeans(), level.name());
        }
        log.info("Order {}: +{} beans for user {} ({} earns {}% of {} paid{})", orderNo, beans, userId, level,
                rules.earnPercent(level), paidAmount, boostPercent == 100 ? "" : ", event boost " + boostPercent + "%");
        return new BeansEarnedDTO(true, beans, level.name());
    }

    @Override
    public GrantDTO grant(GrantRequest request) {
        Long userId = request.getUserId();
        String ref = request.getRef();
        if (userId == null || ref == null || !GIFT_REF.matcher(ref).matches()) {
            throw new BizException(ResultCode.BAD_REQUEST, "userId and a ref of 1 to 80 letters, digits, ':', '_' or '-' are required");
        }
        boolean withCoupon = StringUtils.hasText(request.getCouponCode());
        if (request.getBeans() < 0 || (request.getBeans() == 0 && !withCoupon)
                || (withCoupon && (request.getCouponDiscount() == null || request.getCouponDiscount().signum() <= 0
                || request.getCouponValidDays() <= 0))) {
            throw new BizException(ResultCode.BAD_REQUEST, "A gift needs positive beans or a valid coupon");
        }
        requireActiveCustomer(userId);
        if (memberMapper.selectById(userId) == null) {
            throw new BizException(ResultCode.NOT_A_MEMBER);
        }
        BeanEntry done = find(BONUS, ref);
        if (done != null) {
            return replayGrant(done);
        }
        try {
            CouponDTO coupon = tx.execute(status -> {
                LocalDateTime now = LocalDateTime.now();
                // As with a redeem, the ledger row claims the ref first, so a repeat stops at the unique key.
                BeanEntry entry = entry(userId, BONUS, request.getBeans(), ref,
                        StringUtils.hasText(request.getNote()) ? request.getNote() : ref, now);
                ledger.insert(entry);
                if (request.getBeans() > 0) {
                    memberMapper.addBeans(userId, request.getBeans(), now);
                }
                if (!withCoupon) {
                    return null;
                }
                LocalDateTime expires = LocalDate.now().plusDays(request.getCouponValidDays()).atTime(LocalTime.MAX)
                        .withNano(0);
                BigDecimal minSpend = request.getCouponMinSpend() == null ? BigDecimal.ZERO : request.getCouponMinSpend();
                CouponDTO issued = couponService.issue(userId, request.getCouponCode(), request.getCouponDiscount(),
                        minSpend, expires);
                entry.setCouponId(issued.getId());
                ledger.updateById(entry);
                return issued;
            });
            int balance = memberMapper.selectById(userId).getBeans();
            log.info("Gift {} for user {}: +{} beans{} ({} beans now)", ref, userId, request.getBeans(),
                    coupon == null ? "" : ", coupon " + coupon.getCode() + " (id " + coupon.getId() + ")", balance);
            return new GrantDTO(request.getBeans(), coupon, balance, false);
        } catch (DuplicateKeyException e) {
            BeanEntry again = find(BONUS, ref);
            if (again == null) {
                throw e;
            }
            return replayGrant(again);
        }
    }

    // ---------------------------------------------------------------- helpers

    private void requireActiveCustomer(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "User not found");
        }
        if (!CUSTOMER.equals(user.getRole())) {
            throw new BizException(ResultCode.FORBIDDEN, "Atlas Rewards is for customers");
        }
        if (FROZEN.equals(user.getStatus())) {
            throw new BizException(ResultCode.USER_FROZEN);
        }
    }

    private int qualifyingBeans(Long userId) {
        return ledger.earnedSince(userId, LocalDateTime.now().minusDays(properties.getQualifyingDays()));
    }

    private MemberLevel currentLevel(Long userId) {
        return rules.level(qualifyingBeans(userId));
    }

    private BeanEntry find(String kind, String refNo) {
        return ledger.selectOne(new LambdaQueryWrapper<BeanEntry>()
                .eq(BeanEntry::getKind, kind)
                .eq(BeanEntry::getRefNo, refNo));
    }

    private RedeemVO replayRedeem(BeanEntry entry) {
        CouponDTO coupon = couponService.listByUserId(entry.getUserId()).stream()
                .filter(c -> c.getId().equals(entry.getCouponId()))
                .findFirst()
                .orElse(null);
        log.info("User {}: repeated redeem request {} answered with coupon {}", entry.getUserId(), entry.getRefNo(),
                entry.getCouponId());
        return new RedeemVO(coupon, memberMapper.selectById(entry.getUserId()).getBeans());
    }

    private GrantDTO replayGrant(BeanEntry entry) {
        CouponDTO coupon = entry.getCouponId() == null ? null : couponService.listByUserId(entry.getUserId()).stream()
                .filter(c -> c.getId().equals(entry.getCouponId()))
                .findFirst()
                .orElse(null);
        log.info("User {}: gift {} was already given, answered with the first result", entry.getUserId(),
                entry.getRefNo());
        return new GrantDTO(entry.getBeans(), coupon, memberMapper.selectById(entry.getUserId()).getBeans(), true);
    }

    private static BeanEntry entry(Long userId, String kind, int beans, String refNo, String note,
                                   LocalDateTime now) {
        BeanEntry e = new BeanEntry();
        e.setUserId(userId);
        e.setKind(kind);
        e.setBeans(beans);
        e.setRefNo(refNo);
        e.setNote(note);
        e.setCreateTime(now);
        return e;
    }
}
