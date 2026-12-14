package com.atlas.user.wallet;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.user.entity.TopUp;
import com.atlas.user.entity.User;
import com.atlas.user.mapper.TopUpMapper;
import com.atlas.user.mapper.UserMapper;
import com.atlas.user.service.WalletService;
import com.atlas.user.vo.TopUpVO;
import com.atlas.user.vo.WalletVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Wallet top-ups against a real database (H2 in MySQL mode, same wallet-schema.sql as production):
 * only the offered amounts, a request id counts once, and parallel top-ups never pass the cap.
 */
@SpringBootTest(properties = {
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.url=jdbc:h2:mem:wallet;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.schema-locations=classpath:db/test-user-schema.sql,classpath:db/rewards-schema.sql,"
                + "classpath:db/wallet-schema.sql",
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl",
})
class WalletServiceTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    private WalletService wallet;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private TopUpMapper topUpMapper;

    @Test
    void topUpAddsTheAmountAndItsBonus() {
        long user = user("CUSTOMER", "ACTIVE", "71.00");

        TopUpVO done = wallet.topUp(user, new BigDecimal("100"), "req-1");

        assertThat(done.repeated()).isFalse();
        assertThat(done.bonus()).isEqualByComparingTo("5.00");
        assertThat(done.balance()).isEqualByComparingTo("176.00");
        assertThat(balance(user)).isEqualByComparingTo("176.00");
        WalletVO page = wallet.wallet(user);
        assertThat(page.history()).hasSize(1);
        assertThat(page.history().get(0).balanceAfter()).isEqualByComparingTo("176.00");
    }

    @Test
    void theSameRequestIdAddsMoneyOnce() {
        long user = user("CUSTOMER", "ACTIVE", "0.00");

        wallet.topUp(user, new BigDecimal("50.00"), "double-click");
        TopUpVO again = wallet.topUp(user, new BigDecimal("50.00"), "double-click");

        assertThat(again.repeated()).isTrue();
        assertThat(again.balance()).isEqualByComparingTo("50.00");
        assertThat(balance(user)).isEqualByComparingTo("50.00");
    }

    @Test
    void onlyTheOfferedAmountsCanBeToppedUp() {
        long user = user("CUSTOMER", "ACTIVE", "10.00");

        for (String amount : new String[]{"75", "0", "-50", "1000000"}) {
            assertThatThrownBy(() -> wallet.topUp(user, new BigDecimal(amount), "r-" + amount.replace("-", "m")))
                    .isInstanceOf(BizException.class)
                    .extracting(e -> ((BizException) e).getCode())
                    .isEqualTo(ResultCode.BAD_REQUEST.getCode());
        }
        assertThatThrownBy(() -> wallet.topUp(user, new BigDecimal("50"), "bad id!"))
                .isInstanceOf(BizException.class);
        assertThat(balance(user)).isEqualByComparingTo("10.00");
    }

    @Test
    void staffAndFrozenAccountsCannotTopUp() {
        long barista = user("BARISTA", "ACTIVE", "0.00");
        long frozen = user("CUSTOMER", "FROZEN", "50.00");

        assertThatThrownBy(() -> wallet.topUp(barista, new BigDecimal("50"), "r1"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.FORBIDDEN.getCode());
        assertThatThrownBy(() -> wallet.topUp(frozen, new BigDecimal("50"), "r1"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.USER_FROZEN.getCode());
        assertThat(balance(frozen)).isEqualByComparingTo("50.00");
    }

    @Test
    void aTopUpAboveTheCapIsRefusedAndLeavesNoRow() {
        long user = user("CUSTOMER", "ACTIVE", "1600.00");

        WalletVO page = wallet.wallet(user);
        assertThat(page.options()).filteredOn(WalletVO.Option::allowed)
                .extracting(o -> o.amount().intValue()).containsExactly(50, 100, 200);
        assertThatThrownBy(() -> wallet.topUp(user, new BigDecimal("500"), "too-much"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.WALLET_LIMIT.getCode());
        assertThat(balance(user)).isEqualByComparingTo("1600.00");
        assertThat(topUpMapper.selectCount(new LambdaQueryWrapper<TopUp>().eq(TopUp::getUserId, user))).isZero();
        // The refused request id is free again: the row went with the rolled-back transaction.
        assertThat(wallet.topUp(user, new BigDecimal("200"), "too-much").balance()).isEqualByComparingTo("1815.00");
    }

    @Test
    void parallelTopUpsNeverPassTheCap() throws Exception {
        // 1,500 + 8 x ¥100 (+5): only 4 fit under ¥2,000 (1,500 + 4 x 105 = 1,920; a 5th would be 2,025).
        long user = user("CUSTOMER", "ACTIVE", "1500.00");
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String requestId = "par-" + i;
            Callable<Boolean> task = () -> {
                start.await();
                try {
                    wallet.topUp(user, new BigDecimal("100"), requestId);
                    return true;
                } catch (BizException e) {
                    return false;
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        int ok = 0;
        for (Future<Boolean> f : results) {
            ok += f.get(10, TimeUnit.SECONDS) ? 1 : 0;
        }
        pool.shutdown();

        assertThat(ok).isEqualTo(4);
        assertThat(balance(user)).isEqualByComparingTo("1920.00");
        assertThat(topUpMapper.selectCount(new LambdaQueryWrapper<TopUp>().eq(TopUp::getUserId, user))).isEqualTo(4);
    }

    @Test
    void parallelRepeatsOfOneRequestAddMoneyOnce() throws Exception {
        long user = user("CUSTOMER", "ACTIVE", "0.00");
        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<TopUpVO>> results = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return wallet.topUp(user, new BigDecimal("200"), "same-tap");
            }));
        }
        start.countDown();
        int fresh = 0;
        for (Future<TopUpVO> f : results) {
            fresh += f.get(10, TimeUnit.SECONDS).repeated() ? 0 : 1;
        }
        pool.shutdown();

        assertThat(fresh).isEqualTo(1);
        assertThat(balance(user)).isEqualByComparingTo("215.00");
    }

    private long user(String role, String status, String balance) {
        User u = new User();
        u.setUsername("wallet" + SEQ.incrementAndGet() + "_" + System.nanoTime());
        u.setPassword("x");
        u.setRole(role);
        u.setStatus(status);
        u.setWalletBalance(new BigDecimal(balance));
        u.setCreateTime(LocalDateTime.now());
        u.setUpdateTime(LocalDateTime.now());
        userMapper.insert(u);
        return u.getId();
    }

    private BigDecimal balance(long user) {
        return userMapper.selectById(user).getWalletBalance();
    }
}
