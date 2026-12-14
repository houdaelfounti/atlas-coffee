package com.atlas.promo;

import com.atlas.common.dto.CouponDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.promo.advent.AdventService;
import com.atlas.promo.client.RewardsClient;
import com.atlas.promo.config.PromoProperties;
import com.atlas.promo.event.EventService;
import com.atlas.promo.event.vo.AdventVO;
import com.atlas.promo.event.vo.DoorVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

/**
 * The advent calendar with the real Christmas configuration (application.yml: Dec 14 to 25, door 2 a
 * coupon, door 3 15 beans) on the embedded H2; service-user is mocked and, like the real one, gives each
 * ref once.
 */
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
})
class AdventServiceTest {

    private static final AtomicLong USERS = new AtomicLong(500);

    @TestConfiguration
    static class Clocks {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @Autowired
    private AdventService advent;
    @Autowired
    private EventService events;
    @Autowired
    private TestClock clock;
    @Autowired
    private PromoProperties properties;
    @MockBean
    private RewardsClient rewardsClient;

    /** Refs service-user has already granted: a repeat answers "repeated", as the real ledger does. */
    private final Set<String> granted = ConcurrentHashMap.newKeySet();
    private long user;

    @BeforeEach
    void setUp() {
        user = USERS.incrementAndGet();
        clock.at("2026-12-16T10:00"); // day 3
        properties.getEvents().get("christmas").setEnabled(true);
        serviceUserGrantsOncePerRef();
    }

    private void serviceUserGrantsOncePerRef() {
        doAnswer(inv -> {
            GrantRequest r = inv.getArgument(0);
            boolean repeated = !granted.add(r.getRef());
            CouponDTO coupon = null;
            if (r.getCouponCode() != null) {
                coupon = new CouponDTO();
                coupon.setId((long) r.getRef().hashCode());
                coupon.setCode(r.getCouponCode());
            }
            return Result.ok(new GrantDTO(r.getBeans(), coupon, 50 + r.getBeans(), repeated));
        }).when(rewardsClient).grant(any());
    }

    @Test
    void todaysDoorOpensOnceAndShowsItsGift() {
        DoorVO opened = advent.open(user, 3);
        DoorVO again = advent.open(user, 3);

        assertThat(opened.state()).isEqualTo(DoorVO.OPENED);
        assertThat(opened.gift().beans()).isEqualTo(15);
        assertThat(again.gift().beans()).isEqualTo(15);
        verify(rewardsClient, times(1)).grant(argThat(r ->
                r.getRef().equals("advent:CHRISTMAS_2026:3:" + user) && r.getBeans() == 15 && r.getCouponCode() == null));
    }

    @Test
    void aCouponDoorAsksForTheConfiguredCoupon() {
        clock.at("2026-12-15T08:00"); // day 2: XMAS3

        DoorVO opened = advent.open(user, 2);

        assertThat(opened.gift().couponCode()).isEqualTo("XMAS3");
        assertThat(opened.gift().couponName().getZh()).isEqualTo("满¥15减¥3");
        verify(rewardsClient).grant(argThat(r -> "XMAS3".equals(r.getCouponCode())
                && r.getCouponDiscount().compareTo(new BigDecimal("3.00")) == 0
                && r.getCouponMinSpend().compareTo(new BigDecimal("15.00")) == 0 && r.getCouponValidDays() == 3));
    }

    @Test
    void onlyTodaysDoorCanBeOpened() {
        assertDoorRefused(4, "Door 4 opens on Dec 17");
        assertDoorRefused(2, "Door 2 could only be opened on Dec 15");
        assertDoorRefused(13, "There is no door 13");
        verify(rewardsClient, never()).grant(any());
    }

    @Test
    void theCalendarShowsWhatWasOpenedMissedAndIsStillLocked() {
        advent.open(user, 3);

        AdventVO calendar = advent.calendar(user);

        assertThat(calendar.event().day()).isEqualTo(3);
        assertThat(calendar.opened()).isEqualTo(1);
        assertThat(calendar.doors()).extracting(DoorVO::state).containsExactly(
                "MISSED", "MISSED", "OPENED", "LOCKED", "LOCKED", "LOCKED", "LOCKED", "LOCKED",
                "LOCKED", "LOCKED", "LOCKED", "LOCKED");
        // Gifts behind closed doors stay hidden.
        assertThat(calendar.doors().get(3).gift()).isNull();
    }

    @Test
    void nothingIsStoredWhenServiceUserSaysNo() {
        doReturn(Result.fail(ResultCode.NOT_A_MEMBER.getCode(), "Join Atlas Rewards first")).when(rewardsClient).grant(any());

        assertThatThrownBy(() -> advent.open(user, 3)).isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.NOT_A_MEMBER.getCode());
        assertThat(advent.calendar(user).doors().get(2).state()).isEqualTo(DoorVO.TODAY);
    }

    @Test
    void whenServiceUserIsDownTheDoorStaysClosedAndCanBeOpenedLater() {
        doReturn(Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), "down")).when(rewardsClient).grant(any());
        assertThatThrownBy(() -> advent.open(user, 3)).isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.SERVICE_UNAVAILABLE.getCode());

        serviceUserGrantsOncePerRef(); // service-user is back
        assertThat(advent.open(user, 3).state()).isEqualTo(DoorVO.OPENED);
    }

    @Test
    void parallelClicksOpenTheDoorOnce() throws Exception {
        List<DoorVO> results = inParallel(8, () -> advent.open(user, 3));

        assertThat(results).extracting(d -> d.gift().beans()).containsOnly(15);
        assertThat(advent.calendar(user).opened()).isEqualTo(1);
        // service-user may be asked more than once, but with the same ref: it gives the beans once.
        verify(rewardsClient, atLeastOnce()).grant(argThat(r ->
                r.getRef().equals("advent:CHRISTMAS_2026:3:" + user)));
        assertThat(granted).containsOnlyOnce("advent:CHRISTMAS_2026:3:" + user);
    }

    @Test
    void outsideTheEventThereIsNothingToOpen() {
        clock.at("2026-12-26T10:00");

        assertThat(events.current()).isNull();
        assertThat(advent.calendar(user).event()).isNull();
        assertThatThrownBy(() -> advent.open(user, 1)).isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.EVENT_NOT_ACTIVE.getCode());
    }

    @Test
    void christmasEveIsADoubleBeansDay() {
        clock.at("2026-12-24T09:00");

        assertThat(events.current().doubleBeansToday()).isTrue();
        assertThat(events.current().boostPercent()).isEqualTo(200);
        assertThat(events.current().daysLeft()).isEqualTo(1);
        clock.at("2026-12-23T09:00");
        assertThat(events.current().doubleBeansToday()).isFalse();
    }

    private void assertDoorRefused(int day, String message) {
        assertThatThrownBy(() -> advent.open(user, day)).isInstanceOf(BizException.class)
                .hasMessage(message)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.DOOR_NOT_OPEN.getCode());
    }

    private static <T> List<T> inParallel(int threads, Callable<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
