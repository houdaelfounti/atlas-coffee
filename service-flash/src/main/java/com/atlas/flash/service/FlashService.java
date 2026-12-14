package com.atlas.flash.service;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowException;
import com.atlas.common.auth.Caller;
import com.atlas.common.dto.FlashClaimDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.flash.config.FlashProperties;
import com.atlas.flash.config.SentinelRules;
import com.atlas.flash.drop.Drop;
import com.atlas.flash.drop.DropCatalog;
import com.atlas.flash.drop.DropWindow;
import com.atlas.flash.store.FlashStore;
import com.atlas.flash.vo.DropVO;
import com.atlas.flash.vo.GrabVO;
import com.atlas.flash.vo.MyClaimVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The flash-drop rules (BR-30 to BR-34). A tap passes three gates, cheapest first: the drop must be live
 * (local clock), Sentinel must let it through (crowd and per-customer limits, in memory), and the Lua grab
 * script decides in Redis whether a cup is left and whether this customer already has one. Nothing here
 * touches a database; if Redis cannot be reached, nobody gets a cup (fail closed).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlashService {

    private static final Pattern INSTANCE = Pattern.compile("([a-z0-9-]{1,30}):\\d{8}:\\d{4}");
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final DropCatalog catalog;
    private final FlashStore store;
    private final FlashProperties properties;
    private final Clock clock;

    /** Taps Sentinel turned away since the janitor last reported them (logged in one line, not one each). */
    private final AtomicLong blockedByCrowdRule = new AtomicLong();
    private final AtomicLong blockedPerCustomer = new AtomicLong();

    public List<DropVO> drops(Long customer) {
        ZonedDateTime now = now();
        return catalog.drops().stream().map(d -> view(DropWindow.today(d, now), customer, now)).toList();
    }

    /** BR-30, BR-31, BR-32: one tap; WON or ALREADY, otherwise an error code the front end explains. */
    public GrabVO grab(String key, Long customer, String role) {
        if (Caller.ROLE_BARISTA.equals(role)) {
            throw new BizException(ResultCode.FORBIDDEN, "Flash drops are for customers");
        }
        Drop drop = catalog.require(key);
        ZonedDateTime now = now();
        DropWindow window = DropWindow.today(drop, now);
        if (!window.live(now)) {
            throw notLive(window, now);
        }
        Entry entry = null;
        try {
            entry = SphU.entry(SentinelRules.GRAB, EntryType.IN, 1, customer);
            long nowMs = now.toInstant().toEpochMilli();
            long holdUntil = nowMs + properties.getClaimSeconds() * 1000L;
            FlashStore.Grab grab = redis(() -> store.grab(window.instance(), customer, drop.cups(), nowMs, holdUntil));
            switch (grab.outcome()) {
                case SOLD_OUT -> throw new BizException(ResultCode.FLASH_SOLD_OUT,
                        "All " + drop.cups() + " cups are gone");
                case WON -> {
                    log.info("Flash {}: customer {} got a cup, {} left", window.instance(), customer, grab.left());
                    if (grab.left() == 0) {
                        log.info("Flash {} SOLD OUT {} s after it opened", window.instance(),
                                seconds(nowMs - window.startsAt().toInstant().toEpochMilli()));
                    }
                }
                case ALREADY -> log.debug("Flash {}: customer {} tapped again ({})", window.instance(), customer, grab.state());
            }
            return new GrabVO(grab.outcome().name(), view(window, customer, now()));
        } catch (BlockException e) {
            if (e instanceof ParamFlowException) {
                blockedPerCustomer.incrementAndGet();
                throw new BizException(ResultCode.TOO_MANY_REQUESTS.getCode(),
                        "One tap is enough: you can tap " + properties.getTapsPerSecond() + " times a second");
            }
            blockedByCrowdRule.incrementAndGet();
            throw new BizException(ResultCode.TOO_MANY_REQUESTS.getCode(),
                    "So many people are grabbing right now, tap again");
        } finally {
            if (entry != null) {
                entry.exit(1, customer);
            }
        }
    }

    /** A customer who won but does not want the cup gives it back to the pool (only while not ordered). */
    public DropVO giveBack(String key, Long customer) {
        Drop drop = catalog.require(key);
        ZonedDateTime now = now();
        DropWindow window = DropWindow.today(drop, now);
        if (redis(() -> store.release(window.instance(), customer, "HELD", now.toInstant().toEpochMilli()))) {
            log.info("Flash {}: customer {} gave a cup back", window.instance(), customer);
        }
        return view(window, customer, now());
    }

    /** BR-33, for service-order: the held cup becomes this order's, once. */
    public FlashClaimDTO use(String instance, Long customer, String orderNo) {
        Drop drop = catalog.require(dropKey(instance));
        long now = clock.millis();
        String result = redis(() -> store.use(instance, customer, orderNo, now));
        return switch (result) {
            case "OK" -> {
                log.info("Flash {}: customer {}'s cup is now order {}", instance, customer, orderNo);
                yield new FlashClaimDTO(drop.key(), instance, drop.name(), drop.drinkId(), drop.options(), drop.price());
            }
            case "EXPIRED" -> throw new BizException(ResultCode.FLASH_NO_CLAIM,
                    "Your cup was held for " + properties.getClaimSeconds() + " s and went back to the pool");
            case "USED" -> throw new BizException(ResultCode.FLASH_NO_CLAIM, "Your flash cup is already in another order");
            default -> throw new BizException(ResultCode.FLASH_NO_CLAIM);
        };
    }

    /** BR-34, for service-order: the order was cancelled, refunded or never created; its cup goes back. */
    public boolean release(String instance, Long customer, String orderNo) {
        dropKey(instance);
        boolean released = redis(() -> store.release(instance, customer, "USED:" + orderNo, clock.millis()));
        if (released) {
            log.info("Flash {}: cup back in the pool from order {} (customer {})", instance, orderNo, customer);
        }
        return released;
    }

    /** For the janitor: taps turned away since the last call, as {crowd rule, per-customer rule}. */
    long[] takeBlockedCounts() {
        return new long[]{blockedByCrowdRule.getAndSet(0), blockedPerCustomer.getAndSet(0)};
    }

    // ---------------------------------------------------------------- views

    private DropVO view(DropWindow w, Long customer, ZonedDateTime now) {
        Drop d = w.drop();
        FlashStore.Snapshot s = redis(() -> store.snapshot(w.instance(), d.cups(), customer));
        long startMs = w.startsAt().toInstant().toEpochMilli();
        String status;
        if (w.upcoming(now)) {
            status = "UPCOMING";
        } else if (w.live(now)) {
            status = s.left() <= 0 ? "SOLD_OUT" : "LIVE";
        } else {
            status = "ENDED";
        }
        Double soldOutSeconds = s.soldOutAt() == null || s.soldOutAt() < startMs ? null
                : seconds(s.soldOutAt() - startMs);
        return new DropVO(d.key(), w.instance(), d.name(), d.tagline(), d.drinkId(), d.options(), d.price(),
                d.cups(), Math.max(s.left(), 0), status, startMs, w.endsAt().toInstant().toEpochMilli(),
                w.nextStart(now).toInstant().toEpochMilli(), soldOutSeconds, now.toInstant().toEpochMilli(),
                claim(s.mine()));
    }

    private static MyClaimVO claim(String state) {
        if (state == null) {
            return null;
        }
        if (state.startsWith("HELD:")) {
            return new MyClaimVO("HELD", Long.parseLong(state.substring(5)), null);
        }
        return new MyClaimVO("USED", null, state.substring(5));
    }

    // ---------------------------------------------------------------- helpers

    private BizException notLive(DropWindow w, ZonedDateTime now) {
        if (w.upcoming(now)) {
            return new BizException(ResultCode.FLASH_NOT_LIVE, "The drop starts at " + HH_MM.format(w.startsAt()));
        }
        return new BizException(ResultCode.FLASH_NOT_LIVE,
                "Today's drop has ended; the next one starts tomorrow at " + HH_MM.format(w.startsAt()));
    }

    private static String dropKey(String instance) {
        var m = INSTANCE.matcher(instance == null ? "" : instance);
        if (!m.matches()) {
            throw new BizException(ResultCode.BAD_REQUEST, "Unknown flash drop run");
        }
        return m.group(1);
    }

    /** Redis is the only store: without it nobody gets a cup, and the caller is told so (fail closed). */
    private <T> T redis(Supplier<T> call) {
        try {
            return call.get();
        } catch (DataAccessException e) {
            log.warn("Flash drops paused, Redis cannot be reached: {}", e.getMessage());
            throw new BizException(ResultCode.SERVICE_UNAVAILABLE, "Flash drops are paused for a moment, please try again");
        }
    }

    private ZonedDateTime now() {
        return ZonedDateTime.now(clock);
    }

    private static double seconds(long millis) {
        return Math.round(millis / 100.0) / 10.0;
    }
}
