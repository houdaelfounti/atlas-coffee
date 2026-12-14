package com.atlas.user.rewards;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.CouponDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.user.entity.BeanEntry;
import com.atlas.user.entity.Coupon;
import com.atlas.user.entity.User;
import com.atlas.user.mapper.BeanEntryMapper;
import com.atlas.user.mapper.CouponMapper;
import com.atlas.user.mapper.MemberMapper;
import com.atlas.user.mapper.UserMapper;
import com.atlas.user.service.CouponService;
import com.atlas.user.service.RewardsService;
import com.atlas.user.vo.RedeemVO;
import com.atlas.user.vo.RewardsVO;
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
 * Atlas Rewards against a real database (H2 in MySQL mode, same rewards-schema.sql as production):
 * each order earns once, a request id redeems once, and parallel redeems never overspend.
 */
@SpringBootTest(properties = {
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.url=jdbc:h2:mem:rewards;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.schema-locations=classpath:db/test-user-schema.sql,classpath:db/rewards-schema.sql",
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl",
})
class RewardsServiceTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    private RewardsService rewards;
    @Autowired
    private CouponService coupons;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private MemberMapper memberMapper;
    @Autowired
    private BeanEntryMapper ledger;
    @Autowired
    private CouponMapper couponMapper;

    @Test
    void joiningGivesTheWelcomeBonusOnce() {
        long user = customer("ACTIVE");

        RewardsVO first = rewards.join(user);
        RewardsVO second = rewards.join(user);

        assertThat(first.member()).isTrue();
        assertThat(first.beans()).isEqualTo(50);
        assertThat(first.level()).isEqualTo("GREEN");
        assertThat(second.beans()).isEqualTo(50);
        assertThat(second.history()).hasSize(1);
        assertThat(second.history().get(0).ref()).isEqualTo("WELCOME");
    }

    @Test
    void customersWhoHaveNotJoinedEarnNothing() {
        long user = customer("ACTIVE");

        BeansEarnedDTO earned = rewards.earn(user, order(), new BigDecimal("30.00"));

        assertThat(earned.isMember()).isFalse();
        assertThat(earned.getBeans()).isZero();
        assertThat(rewards.status(user).member()).isFalse();
    }

    @Test
    void anOrderEarnsOnceHoweverOftenItIsCredited() {
        long user = member();
        String orderNo = order();

        BeansEarnedDTO first = rewards.earn(user, orderNo, new BigDecimal("33.90"));
        BeansEarnedDTO retry = rewards.earn(user, orderNo, new BigDecimal("33.90"));

        assertThat(first.getBeans()).isEqualTo(33);
        assertThat(retry.getBeans()).isEqualTo(33);
        assertThat(beans(user)).isEqualTo(50 + 33);
    }

    @Test
    void parallelCreditsOfOneOrderCountOnce() throws Exception {
        long user = member();
        String orderNo = order();

        List<BeansEarnedDTO> results = inParallel(10, () -> rewards.earn(user, orderNo, new BigDecimal("28.00")));

        assertThat(results).allSatisfy(r -> assertThat(r.getBeans()).isEqualTo(28));
        assertThat(beans(user)).isEqualTo(50 + 28);
        assertThat(ledger.selectCount(new LambdaQueryWrapper<BeanEntry>().eq(BeanEntry::getRefNo, orderNo)))
                .isEqualTo(1);
    }

    @Test
    void goldMembersEarnTwentyPercentMoreAndOldOrdersStopCounting() {
        long user = member();
        // 450 beans earned 13 months ago no longer count towards the level...
        earnedAt(user, 450, LocalDateTime.now().minusDays(400));
        assertThat(rewards.status(user).level()).isEqualTo("GREEN");
        // ...480 this year plus a ¥20 order reach Gold (500); the next order earns at 120%.
        earnedAt(user, 480, LocalDateTime.now().minusDays(30));
        assertThat(rewards.earn(user, order(), new BigDecimal("20.00")).getLevel()).isEqualTo("GREEN");

        RewardsVO status = rewards.status(user);
        assertThat(status.level()).isEqualTo("GOLD");
        assertThat(status.qualifyingBeans()).isEqualTo(500);
        assertThat(status.beansToGold()).isZero();
        BeansEarnedDTO gold = rewards.earn(user, order(), new BigDecimal("30.00"));
        assertThat(gold.getLevel()).isEqualTo("GOLD");
        assertThat(gold.getBeans()).isEqualTo(36);
    }

    @Test
    void redeemingTurnsBeansIntoACoupon() {
        long user = member();
        rewards.earn(user, order(), new BigDecimal("40.00")); // 50 + 40 = 90

        RedeemVO redeemed = rewards.redeem(user, "BEANS3", "req-1");

        CouponDTO coupon = redeemed.coupon();
        assertThat(redeemed.beans()).isEqualTo(30);
        assertThat(coupon.getCode()).isEqualTo("BEANS3");
        assertThat(coupon.getStatus()).isEqualTo("UNUSED");
        assertThat(coupon.getDiscountAmount()).isEqualByComparingTo("3.00");
        assertThat(coupon.getExpireTime()).isAfter(LocalDateTime.now().plusDays(29));
        // An ordinary coupon from here on: the checkout rules (BR-05) apply.
        assertThat(coupons.validate(user, coupon.getId(), new BigDecimal("20.00")).getId()).isEqualTo(coupon.getId());
        assertThatThrownBy(() -> coupons.validate(user, coupon.getId(), new BigDecimal("19.99")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void notEnoughBeansChangesNothing() {
        long user = member(); // 50 beans

        assertThatThrownBy(() -> rewards.redeem(user, "BEANS3", "req-1"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode())
                .isEqualTo(ResultCode.INSUFFICIENT_BEANS.getCode());

        assertThat(beans(user)).isEqualTo(50);
        assertThat(couponMapper.selectCount(new LambdaQueryWrapper<Coupon>().eq(Coupon::getUserId, user))).isZero();
        assertThat(rewards.status(user).history()).hasSize(1); // only the welcome bonus
    }

    @Test
    void aRepeatedRequestRedeemsOnce() {
        long user = member();
        rewards.earn(user, order(), new BigDecimal("100.00")); // 150

        RedeemVO first = rewards.redeem(user, "BEANS3", "double-click");
        RedeemVO again = rewards.redeem(user, "BEANS3", "double-click");

        assertThat(again.coupon().getId()).isEqualTo(first.coupon().getId());
        assertThat(beans(user)).isEqualTo(90);
    }

    @Test
    void parallelRedeemsNeverSpendMoreThanTheBalance() throws Exception {
        long user = member();
        rewards.earn(user, order(), new BigDecimal("100.00")); // 150 beans: two BEANS3 (60 each), not three

        AtomicInteger n = new AtomicInteger();
        List<Object> results = inParallel(6, () -> {
            try {
                return rewards.redeem(user, "BEANS3", "parallel-" + n.incrementAndGet());
            } catch (BizException e) {
                return e.getCode();
            }
        });

        assertThat(results.stream().filter(RedeemVO.class::isInstance)).hasSize(2);
        assertThat(results.stream().filter(r -> r.equals(ResultCode.INSUFFICIENT_BEANS.getCode()))).hasSize(4);
        assertThat(beans(user)).isEqualTo(30);
        assertThat(couponMapper.selectCount(new LambdaQueryWrapper<Coupon>().eq(Coupon::getUserId, user)))
                .isEqualTo(2);
    }

    @Test
    void frozenCustomersAndStaffCannotJoin() {
        long frozen = customer("FROZEN");
        long barista = user("BARISTA", "ACTIVE");

        assertThatThrownBy(() -> rewards.join(frozen))
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.USER_FROZEN.getCode());
        assertThatThrownBy(() -> rewards.join(barista))
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.FORBIDDEN.getCode());
        assertThatThrownBy(() -> rewards.redeem(customer("ACTIVE"), "BEANS3", null))
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.NOT_A_MEMBER.getCode());
        assertThatThrownBy(() -> rewards.redeem(member(), "NOPE", null))
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.NOT_FOUND.getCode());
    }

    // ---------------------------------------------------------------- event gifts and boost (BR-17, BR-19)

    @Test
    void aGiftIsGivenOncePerRef() throws Exception {
        long user = member();
        GrantRequest gift = new GrantRequest(user, "advent:TEST:3:" + user, "ADVENT:3", 15, null, null, null, 0);

        List<GrantDTO> results = inParallel(6, () -> rewards.grant(gift));

        assertThat(beans(user)).isEqualTo(65);
        assertThat(results).extracting(GrantDTO::getBalance).containsOnly(65);
        assertThat(results).filteredOn(r -> !r.isRepeated()).hasSize(1);
        // Bonus beans can be spent but do not count towards Gold.
        assertThat(rewards.status(user).qualifyingBeans()).isZero();
        assertThat(rewards.status(user).history().get(0).ref()).isEqualTo("ADVENT:3");
    }

    @Test
    void aCouponGiftCreatesOneCoupon() {
        long user = member();
        GrantRequest gift = new GrantRequest(user, "advent:TEST:2:" + user, "ADVENT:2", 0, "XMAS5",
                new BigDecimal("5.00"), new BigDecimal("25.00"), 3);

        GrantDTO first = rewards.grant(gift);
        GrantDTO again = rewards.grant(gift);

        assertThat(first.getCoupon().getCode()).isEqualTo("XMAS5");
        assertThat(first.getCoupon().getMinSpend()).isEqualByComparingTo("25.00");
        assertThat(again.isRepeated()).isTrue();
        assertThat(again.getCoupon().getId()).isEqualTo(first.getCoupon().getId());
        assertThat(coupons.listByUserId(user)).hasSize(1);
        assertThat(beans(user)).isEqualTo(50);
    }

    @Test
    void giftsAreForMembers() {
        long user = customer("ACTIVE");
        GrantRequest gift = new GrantRequest(user, "advent:TEST:1:" + user, "ADVENT:1", 10, null, null, null, 0);

        assertThatThrownBy(() -> rewards.grant(gift)).isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.NOT_A_MEMBER.getCode());
    }

    @Test
    void aDoubleBeansDayDoublesTheOrdersBeans() {
        long user = member();

        BeansEarnedDTO doubled = rewards.earn(user, order(), new BigDecimal("33.90"), 200);

        assertThat(doubled.getBeans()).isEqualTo(66);
        assertThat(beans(user)).isEqualTo(116);
        assertThatThrownBy(() -> rewards.earn(user, order(), new BigDecimal("10.00"), 1000))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.BAD_REQUEST.getCode());
    }

    // ---------------------------------------------------------------- helpers

    private long member() {
        long user = customer("ACTIVE");
        rewards.join(user);
        return user;
    }

    private long customer(String status) {
        return user("CUSTOMER", status);
    }

    private long user(String role, String status) {
        User u = new User();
        u.setUsername("rewards-test-" + SEQ.incrementAndGet());
        u.setPassword("x");
        u.setRole(role);
        u.setStatus(status);
        u.setWalletBalance(BigDecimal.ZERO);
        userMapper.insert(u);
        return u.getId();
    }

    private static String order() {
        return "T" + System.nanoTime() + SEQ.incrementAndGet();
    }

    private int beans(long user) {
        return memberMapper.selectById(user).getBeans();
    }

    private void earnedAt(long user, int beans, LocalDateTime when) {
        BeanEntry e = new BeanEntry();
        e.setUserId(user);
        e.setKind(BeanEntry.EARN);
        e.setBeans(beans);
        e.setRefNo(order());
        e.setNote(e.getRefNo());
        e.setCreateTime(when);
        ledger.insert(e);
        memberMapper.addBeans(user, beans, when);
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
                results.add(f.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
