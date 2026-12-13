package com.atlas.promo.advent;

import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.promo.client.Remote;
import com.atlas.promo.client.RewardsClient;
import com.atlas.promo.config.PromoProperties;
import com.atlas.promo.config.PromoProperties.CouponSpec;
import com.atlas.promo.config.PromoProperties.Door;
import com.atlas.promo.event.EventCalendar;
import com.atlas.promo.event.EventService;
import com.atlas.promo.event.SeasonEvent;
import com.atlas.promo.event.vo.AdventVO;
import com.atlas.promo.event.vo.DoorVO;
import com.atlas.promo.event.vo.GiftVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The advent calendar (BR-17). A member opens one door a day, on its own day only; the gift is credited
 * by service-user, which gives each ref once. Order of steps: the gift first, then the local record.
 * A crash or a lost answer in between leaves no record, so the customer simply opens the door again and
 * service-user answers with the first gift instead of giving a second one. No compensation is needed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdventService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

    private final EventCalendar calendar;
    private final EventService eventService;
    private final AdventDoorMapper doorMapper;
    private final RewardsClient rewardsClient;
    private final PromoProperties properties;

    public AdventVO calendar(Long userId) {
        LocalDate today = calendar.today();
        SeasonEvent event = calendar.activeOn(today).orElse(null);
        if (event == null) {
            return new AdventVO(null, List.of(), 0);
        }
        Map<Integer, AdventDoor> opened = openedDoors(userId, event.code()).stream()
                .collect(Collectors.toMap(AdventDoor::getDoorDay, Function.identity(), (a, b) -> a));
        int todayDay = event.dayOf(today);
        List<DoorVO> doors = new ArrayList<>();
        for (int day = 1; day <= event.doorCount(); day++) {
            AdventDoor done = opened.get(day);
            if (done != null) {
                doors.add(toVO(done));
            } else {
                String state = day == todayDay ? DoorVO.TODAY : day < todayDay ? DoorVO.MISSED : DoorVO.LOCKED;
                doors.add(new DoorVO(day, event.dateOf(day), state, null, null));
            }
        }
        return new AdventVO(eventService.toVO(event, today), doors, opened.size());
    }

    public DoorVO open(Long userId, int day) {
        LocalDate today = calendar.today();
        SeasonEvent event = calendar.activeOn(today)
                .orElseThrow(() -> new BizException(ResultCode.EVENT_NOT_ACTIVE));
        if (day < 1 || day > event.doorCount()) {
            throw new BizException(ResultCode.DOOR_NOT_OPEN, "There is no door " + day);
        }
        int todayDay = event.dayOf(today);
        if (day != todayDay) {
            String date = DAY.format(event.dateOf(day));
            throw new BizException(ResultCode.DOOR_NOT_OPEN, day > todayDay
                    ? "Door " + day + " opens on " + date
                    : "Door " + day + " could only be opened on " + date);
        }
        AdventDoor done = find(userId, event.code(), day);
        if (done != null) {
            return toVO(done);
        }

        Door gift = event.doors().get(day - 1);
        CouponSpec coupon = couponOf(gift);
        String ref = "advent:" + event.code() + ":" + day + ":" + userId;
        GrantRequest request = new GrantRequest(userId, ref, "ADVENT:" + day, Math.max(gift.getBeans(), 0),
                coupon == null ? null : gift.getCoupon(),
                coupon == null ? null : coupon.getDiscount(),
                coupon == null ? null : coupon.getMinSpend(),
                coupon == null ? 0 : coupon.getValidDays());
        // Membership, a frozen account and the role are checked by service-user (1015, 1001, 403).
        GrantDTO granted = Remote.call("service-user", () -> rewardsClient.grant(request));

        AdventDoor door = new AdventDoor();
        door.setUserId(userId);
        door.setEventCode(event.code());
        door.setDoorDay(day);
        door.setDoorDate(event.dateOf(day));
        door.setBeans(granted.getBeans());
        door.setCouponCode(granted.getCoupon() == null ? null : granted.getCoupon().getCode());
        door.setCouponId(granted.getCoupon() == null ? null : granted.getCoupon().getId());
        door.setOpenTime(LocalDateTime.now());
        try {
            doorMapper.insert(door);
        } catch (DuplicateKeyException e) {
            // A second click raced this one; service-user gave the gift once, both show the same door.
            return toVO(find(userId, event.code(), day));
        }
        log.info("Advent door {} of {} opened by user {}: +{} beans{}{}", day, event.code(), userId,
                door.getBeans(), door.getCouponCode() == null ? "" : ", coupon " + door.getCouponCode(),
                granted.isRepeated() ? " (gift already given, record restored)" : "");
        return toVO(door);
    }

    // ---------------------------------------------------------------- helpers

    private CouponSpec couponOf(Door gift) {
        if (!StringUtils.hasText(gift.getCoupon())) {
            return null;
        }
        CouponSpec spec = properties.getCoupons().get(gift.getCoupon());
        if (spec == null || spec.getDiscount() == null) {
            // A typo in the calendar must not block the door: give the beans, log the problem.
            log.error("Advent coupon {} is not defined under atlas.promo.coupons; door gives beans only",
                    gift.getCoupon());
            if (gift.getBeans() <= 0) {
                throw new BizException(ResultCode.SERVICE_UNAVAILABLE, "This door is not ready yet, please try later");
            }
        }
        return spec == null || spec.getDiscount() == null ? null : spec;
    }

    private DoorVO toVO(AdventDoor door) {
        GiftVO gift;
        if (door.getCouponCode() == null) {
            gift = new GiftVO(door.getBeans(), null, null, null, null, null);
        } else {
            CouponSpec spec = properties.getCoupons().get(door.getCouponCode());
            gift = spec == null
                    ? new GiftVO(door.getBeans(), door.getCouponCode(), null, null, null, null)
                    : new GiftVO(door.getBeans(), door.getCouponCode(),
                    new LocalizedText(spec.getNameEn(), spec.getNameZh()), spec.getDiscount(), spec.getMinSpend(),
                    spec.getValidDays());
        }
        return new DoorVO(door.getDoorDay(), door.getDoorDate(), DoorVO.OPENED, gift, door.getOpenTime());
    }

    private AdventDoor find(Long userId, String eventCode, int day) {
        return doorMapper.selectOne(new LambdaQueryWrapper<AdventDoor>()
                .eq(AdventDoor::getUserId, userId)
                .eq(AdventDoor::getEventCode, eventCode)
                .eq(AdventDoor::getDoorDay, day));
    }

    private List<AdventDoor> openedDoors(Long userId, String eventCode) {
        return doorMapper.selectList(new LambdaQueryWrapper<AdventDoor>()
                .eq(AdventDoor::getUserId, userId)
                .eq(AdventDoor::getEventCode, eventCode));
    }
}
