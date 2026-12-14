package com.atlas.flash;

import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import com.atlas.common.dto.FlashClaimDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.flash.config.FlashProperties;
import com.atlas.flash.config.SentinelRules;
import com.atlas.flash.drop.DropCatalog;
import com.atlas.flash.service.FlashService;
import com.atlas.flash.store.FlashStore;
import com.atlas.flash.store.FlashStore.Outcome;
import com.atlas.flash.vo.DropVO;
import com.atlas.flash.vo.GrabVO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Lua scripts against a real Redis: they are where "exactly N cups, one per customer" is decided, so they
 * are tested where they run. Uses database 15 and keys of its own (deleted afterwards). Skipped, not failed,
 * when no Redis answers on localhost:6379 (the other modules' tests need no infrastructure at all).
 */
class FlashRedisTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private static FlashStore store;
    private final List<String> runs = new ArrayList<>();

    @BeforeAll
    static void connect() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration("localhost", 6379);
        config.setDatabase(15);
        factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        boolean up;
        try {
            up = "PONG".equals(redis.execute((RedisCallback<String>) RedisConnection::ping));
        } catch (RuntimeException e) {
            up = false;
        }
        assumeTrue(up, "No Redis on localhost:6379, flash Redis tests skipped");
        store = new FlashStore(redis);
    }

    @AfterEach
    void deleteKeys() {
        for (String run : runs) {
            Set<String> keys = redis.keys("flash:{" + run + "}:*");
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
            }
        }
        FlowRuleManager.loadRules(List.of());
        ParamFlowRuleManager.loadRules(List.of());
    }

    @AfterAll
    static void disconnect() {
        if (factory != null) {
            factory.destroy();
        }
    }

    // ---------------------------------------------------------------- the scripts

    @Test
    void twoHundredCustomersAtOnceForFiftyCupsExactlyFiftyWin() throws Exception {
        String run = run();
        long now = System.currentTimeMillis();
        List<Outcome> outcomes = inParallel(200, i -> store.grab(run, 1000 + i, 50, now, now + 120_000).outcome());

        assertThat(outcomes.stream().filter(o -> o == Outcome.WON)).hasSize(50);
        assertThat(outcomes.stream().filter(o -> o == Outcome.SOLD_OUT)).hasSize(150);
        assertThat(redis.opsForHash().size("flash:{" + run + "}:holders")).isEqualTo(50);
        assertThat(redis.opsForValue().get("flash:{" + run + "}:stock")).isEqualTo("0");
        assertThat(store.snapshot(run, 50, null).soldOutAt()).isNotNull();
    }

    @Test
    void oneCustomerTappingTenTimesAtOnceGetsOneCup() throws Exception {
        String run = run();
        long now = System.currentTimeMillis();
        List<Outcome> outcomes = inParallel(10, i -> store.grab(run, 7, 50, now, now + 120_000).outcome());

        assertThat(outcomes.stream().filter(o -> o == Outcome.WON)).hasSize(1);
        assertThat(outcomes.stream().filter(o -> o == Outcome.ALREADY)).hasSize(9);
        assertThat(store.snapshot(run, 50, 7L).left()).isEqualTo(49);
    }

    @Test
    void aWonCupGoesIntoOneOrderOnlyAndComesBackOnceWhenThatOrderIsCancelled() {
        String run = run();
        long now = System.currentTimeMillis();
        store.grab(run, 7, 3, now, now + 120_000);

        assertThat(store.use(run, 7, "A1", now)).isEqualTo("OK");
        assertThat(store.use(run, 7, "A1", now)).isEqualTo("OK");      // the same order again: harmless
        assertThat(store.use(run, 7, "B2", now)).isEqualTo("USED");    // a second order: no
        assertThat(store.use(run, 8, "C3", now)).isEqualTo("NONE");    // a customer without a cup: no
        assertThat(store.release(run, 7, "USED:B2", now)).isFalse();   // the wrong order cannot give it back
        assertThat(store.release(run, 7, "USED:A1", now)).isTrue();
        assertThat(store.release(run, 7, "USED:A1", now)).isFalse();   // never twice (BR-34)
        assertThat(store.snapshot(run, 3, 7L).left()).isEqualTo(3);
        assertThat(store.snapshot(run, 3, 7L).mine()).isNull();
    }

    @Test
    void aCupThatIsNotOrderedInTimeGoesBackAndTheCustomerMayTryAgain() {
        String run = run();
        long now = System.currentTimeMillis();
        store.grab(run, 7, 1, now, now + 1_000);
        assertThat(store.grab(run, 8, 1, now, now + 1_000).outcome()).isEqualTo(Outcome.SOLD_OUT);

        assertThat(store.releaseExpired(now + 500)).doesNotContainKey(run);
        assertThat(store.releaseExpired(now + 2_000)).containsEntry(run, 1);

        assertThat(store.use(run, 7, "LATE", now + 2_000)).isEqualTo("NONE");
        assertThat(store.grab(run, 8, 1, now + 2_000, now + 122_000).outcome()).isEqualTo(Outcome.WON);
    }

    // ---------------------------------------------------------------- the service on top

    @Test
    void theServiceOpensOnTimeServesCustomersOnlyAndSaysWhenItIsSoldOut() {
        FlashService service = service(2, ZonedDateTime.of(2026, 12, 14, 15, 0, 5, 0, SHANGHAI));
        FlashService early = service(2, ZonedDateTime.of(2026, 12, 14, 14, 59, 0, 0, SHANGHAI));

        assertThatThrownBy(() -> early.grab(key, 1L, "CUSTOMER"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.FLASH_NOT_LIVE.getCode());
        assertThatThrownBy(() -> service.grab(key, 4L, "BARISTA"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.FORBIDDEN.getCode());

        GrabVO first = service.grab(key, 1L, "CUSTOMER");
        assertThat(first.result()).isEqualTo("WON");
        assertThat(first.drop().mine().state()).isEqualTo("HELD");
        assertThat(service.grab(key, 1L, "CUSTOMER").result()).isEqualTo("ALREADY");
        assertThat(service.grab(key, 2L, "CUSTOMER").drop().status()).isEqualTo("SOLD_OUT");
        assertThatThrownBy(() -> service.grab(key, 3L, "CUSTOMER"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.FLASH_SOLD_OUT.getCode());

        // Customer 1 gives the cup back: customer 3 gets it, and it can go into an order once.
        assertThat(service.giveBack(key, 1L).cupsLeft()).isEqualTo(1);
        DropVO drop = service.grab(key, 3L, "CUSTOMER").drop();
        FlashClaimDTO claim = service.use(drop.instance(), 3L, "ORDER-3");
        assertThat(claim.getPrice()).isEqualByComparingTo("9.90");
        assertThat(claim.getDrinkId()).isEqualTo(9L);
        assertThatThrownBy(() -> service.use(drop.instance(), 3L, "ORDER-4"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.FLASH_NO_CLAIM.getCode());
        assertThat(service.release(drop.instance(), 3L, "ORDER-3")).isTrue();
        assertThat(service.release(drop.instance(), 3L, "ORDER-3")).isFalse();
    }

    @Test
    void oneCustomerTappingInALoopIsSlowedDownBySentinelAndOthersAreNot() {
        FlashProperties props = new FlashProperties();
        props.setTapsPerSecond(2);
        props.setGrabQps(1000);
        new SentinelRules(props).load();
        FlashService service = service(50, ZonedDateTime.of(2026, 12, 14, 15, 0, 5, 0, SHANGHAI));

        int busy = 0;
        for (int i = 0; i < 8; i++) {
            try {
                service.grab(key, 1L, "CUSTOMER");
            } catch (BizException e) {
                assertThat(e.getCode()).isEqualTo(ResultCode.TOO_MANY_REQUESTS.getCode());
                busy++;
            }
        }

        // 8 taps in well under a second, 2 allowed per second: at most 4 pass even across a second boundary.
        assertThat(busy).isGreaterThanOrEqualTo(4);
        assertThat(service.grab(key, 2L, "CUSTOMER").result()).isEqualTo("WON");
    }

    // ---------------------------------------------------------------- helpers

    private String key;

    /** A fresh run name so tests never share cups. */
    private String run() {
        String run = "test-" + ThreadLocalRandom.current().nextInt(1_000_000) + ":20261214:1500";
        runs.add(run);
        return run;
    }

    /** A service whose clock is fixed at {@code now}, selling a drop of {@code cups} at 15:00 for 30 min. */
    private FlashService service(int cups, ZonedDateTime now) {
        if (key == null) {
            key = "test-" + ThreadLocalRandom.current().nextInt(1_000_000);
            runs.add(key + ":20261214:1500");
        }
        FlashProperties props = new FlashProperties();
        FlashProperties.Drop drop = DropCatalogTest.coconut();
        drop.setCups(cups);
        props.getDrops().put(key, drop);
        return new FlashService(new DropCatalog(props), store, props, Clock.fixed(now.toInstant(), SHANGHAI));
    }

    private interface Tap<T> {
        T run(int i);
    }

    private static <T> List<T> inParallel(int n, Tap<T> tap) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(n, 64));
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int index = i;
            futures.add(pool.submit(() -> {
                start.await();
                return tap.run(index);
            }));
        }
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> f : futures) {
            results.add(f.get());
        }
        pool.shutdown();
        return results;
    }
}
