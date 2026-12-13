package com.atlas.order.service;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.order.client.CouponClient;
import com.atlas.order.client.MenuClient;
import com.atlas.order.client.PromoClient;
import com.atlas.order.client.RewardsClient;
import com.atlas.order.client.UserClient;
import com.atlas.order.entity.Order;
import com.atlas.order.entity.OrderItem;
import com.atlas.order.mapper.OrderItemMapper;
import com.atlas.order.mapper.OrderMapper;
import com.atlas.order.service.support.RewardsCreditor;
import com.atlas.order.vo.OrderProgressVO;
import com.atlas.order.vo.OrderVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.atlas.common.enums.OrderStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * After payment: refund before preparation, the refund/prepare race, pickup codes hidden from staff and the
 * wait estimate. Runs on the embedded H2 with the other services mocked: no Nacos, Redis or MySQL needed.
 */
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.sentinel.enabled=false",
        "atlas.order.timeout-scan-interval-ms=3600000",
        "atlas.order.prep-seconds-per-item=60",
})
class OrderLifecycleTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final BigDecimal PAID_AMOUNT = new BigDecimal("30.00");
    private static final long COUPON = 7L;
    private static final long BARISTA = 4L;

    @Autowired
    private OrderLifecycleService lifecycle;
    @Autowired
    private OrderService orders;
    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private OrderItemMapper orderItemMapper;

    @MockBean
    private UserClient userClient;
    @MockBean
    private CouponClient couponClient;
    @MockBean
    private MenuClient menuClient;
    @MockBean
    private RewardsClient rewardsClient;
    @MockBean
    private PromoClient promoClient;
    @Autowired
    private RewardsCreditor rewardsCreditor;

    @BeforeEach
    void remoteCallsSucceed() {
        when(userClient.restoreBalance(anyLong(), any())).thenReturn(Result.ok(true));
        when(couponClient.restore(anyLong())).thenReturn(Result.ok(true));
        when(menuClient.restoreStock(anyList())).thenReturn(Result.ok(true));
    }

    @Test
    void refundReturnsPaymentCouponAndStockExactlyOnce() {
        Order order = paidOrder(LocalDateTime.now(), 2);

        OrderVO refunded = lifecycle.refund(order.getOrderNo(), order.getUserId());

        assertThat(refunded.status()).isEqualTo(REFUNDED.name());
        assertThat(refunded.pickupCode()).isNull();
        assertThat(refunded.refundTime()).isNotNull();
        // A second click changes nothing (BR-12).
        assertThatThrownBy(() -> lifecycle.refund(order.getOrderNo(), order.getUserId()))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_STATUS_INVALID.getCode());
        verify(userClient, times(1)).restoreBalance(eq(order.getUserId()), argThat(a -> a.compareTo(PAID_AMOUNT) == 0));
        verify(couponClient, times(1)).restore(COUPON);
        verify(menuClient, times(1)).restoreStock(argThat(lines -> lines.size() == 1 && lines.get(0).getQuantity() == 2));
    }

    @Test
    void noRefundOnceTheBaristaHasStarted() {
        Order order = paidOrder(LocalDateTime.now(), 1);
        lifecycle.prepare(order.getOrderNo());

        assertThatThrownBy(() -> lifecycle.refund(order.getOrderNo(), order.getUserId()))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_ALREADY_STARTED.getCode());
        verifyNoInteractions(userClient, couponClient, menuClient);
    }

    @Test
    void baristaCannotStartARefundedOrder() {
        Order order = paidOrder(LocalDateTime.now(), 1);
        lifecycle.refund(order.getOrderNo(), order.getUserId());

        assertThatThrownBy(() -> lifecycle.prepare(order.getOrderNo()))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_REFUNDED.getCode());
    }

    @Test
    void anotherCustomerCannotRefund() {
        Order order = paidOrder(LocalDateTime.now(), 1);

        assertThatThrownBy(() -> lifecycle.refund(order.getOrderNo(), order.getUserId() + 1))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.NOT_FOUND.getCode());
        assertThat(status(order)).isEqualTo(PAID.name());
    }

    /**
     * The customer taps "Cancel and refund" while the barista taps "Start preparing", each twice. Both are
     * conditional updates on status PAID, so for every order exactly one call wins, and money goes back only
     * when the refund won. (Prepare usually wins: refund first reads the order to check its owner.)
     */
    @Test
    void refundAndPrepareRaceExactlyOneWins() throws Exception {
        int rounds = 20;
        ExecutorService pool = Executors.newFixedThreadPool(4);
        int refundsWon = 0;
        try {
            for (int round = 0; round < rounds; round++) {
                Order order = paidOrder(LocalDateTime.now(), 1);
                CountDownLatch start = new CountDownLatch(1);
                List<Future<Boolean>> calls = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    boolean refund = i % 2 == 0;
                    calls.add(pool.submit(() -> {
                        start.await();
                        try {
                            if (refund) {
                                lifecycle.refund(order.getOrderNo(), order.getUserId());
                            } else {
                                lifecycle.prepare(order.getOrderNo());
                            }
                            return true;
                        } catch (BizException e) {
                            return false;
                        }
                    }));
                }
                start.countDown();
                int winners = 0;
                for (Future<Boolean> call : calls) {
                    winners += call.get(10, TimeUnit.SECONDS) ? 1 : 0;
                }

                String status = status(order);
                assertThat(winners).as("calls that changed order %s", order.getOrderNo()).isEqualTo(1);
                assertThat(status).isIn(REFUNDED.name(), PREPARING.name());
                boolean refunded = REFUNDED.name().equals(status);
                refundsWon += refunded ? 1 : 0;
                verify(userClient, times(refunded ? 1 : 0)).restoreBalance(eq(order.getUserId()), any());
            }
        } finally {
            pool.shutdownNow();
        }
        verify(couponClient, times(refundsWon)).restore(COUPON);
        verify(menuClient, times(refundsWon)).restoreStock(anyList());
    }

    @Test
    void staffNeverSeeThePickupCode() {
        Order order = paidOrder(LocalDateTime.now(), 1);

        OrderVO inQueue = lifecycle.queue().stream()
                .filter(o -> o.orderNo().equals(order.getOrderNo())).findFirst().orElseThrow();
        assertThat(inQueue.pickupCode()).isNull();
        assertThat(orders.getDetail(order.getOrderNo(), BARISTA, "BARISTA").pickupCode()).isNull();
        assertThat(lifecycle.prepare(order.getOrderNo()).pickupCode()).isNull();
        assertThat(lifecycle.ready(order.getOrderNo()).pickupCode()).isNull();
        // The customer still sees it, and handing over with it works.
        assertThat(orders.getDetail(order.getOrderNo(), order.getUserId(), "CUSTOMER").pickupCode())
                .isEqualTo(order.getPickupCode());
        OrderVO done = lifecycle.pickup(order.getOrderNo(), order.getPickupCode());
        assertThat(done.status()).isEqualTo(PICKED_UP.name());
        assertThat(done.prepareTime()).isNotNull();
        assertThat(done.readyTime()).isNotNull();
        assertThat(done.pickupTime()).isNotNull();
    }

    /** 60 s per item (see properties). Paid long ago, so orders from the other tests are all behind these. */
    @Test
    void waitEstimateCountsOrdersPaidEarlier() {
        LocalDateTime morning = LocalDateTime.of(2000, 1, 1, 8, 0);
        Order first = paidOrder(morning, 2);
        Order second = paidOrder(morning.plusMinutes(1), 1);
        Order third = paidOrder(morning.plusMinutes(2), 3);

        assertThat(progress(first)).isEqualTo(new OrderProgressVO(0, 0, 2));
        assertThat(progress(second)).isEqualTo(new OrderProgressVO(1, 2, 3));
        assertThat(progress(third)).isEqualTo(new OrderProgressVO(2, 3, 6));

        // An order being made still counts; once it is ready it no longer does.
        lifecycle.prepare(first.getOrderNo());
        assertThat(progress(third)).isEqualTo(new OrderProgressVO(2, 3, 6));
        lifecycle.ready(first.getOrderNo());
        assertThat(progress(third)).isEqualTo(new OrderProgressVO(1, 1, 4));
        assertThat(progress(first)).isNull();
    }

    // ---------------------------------------------------------------- helpers

    // ---------------------------------------------------------------- Atlas Rewards at pickup

    @Test
    void pickupCreditsTheBeansOnce() {
        Order order = readyOrder();
        when(rewardsClient.earn(order.getUserId(), order.getOrderNo(), PAID_AMOUNT, 100))
                .thenReturn(Result.ok(new BeansEarnedDTO(true, 30, "GREEN")));

        OrderVO picked = lifecycle.pickup(order.getOrderNo(), order.getPickupCode());

        assertThat(picked.status()).isEqualTo(PICKED_UP.name());
        assertThat(picked.beansEarned()).isEqualTo(30);
        // Confirmed, so the retry job leaves it alone.
        rewardsCreditor.retryPending();
        verify(rewardsClient, times(1)).earn(anyLong(), eq(order.getOrderNo()), any(), anyInt());
    }

    @Test
    void pickupDoesNotWaitForRewardsAndTheRetryJobCreditsLater() {
        Order order = readyOrder();
        when(rewardsClient.earn(anyLong(), eq(order.getOrderNo()), any(), anyInt()))
                .thenReturn(Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), "The user service is unavailable"));

        OrderVO picked = lifecycle.pickup(order.getOrderNo(), order.getPickupCode());

        assertThat(picked.status()).isEqualTo(PICKED_UP.name());
        assertThat(picked.beansEarned()).isNull();

        // service-user is back: the job credits the order, once.
        when(rewardsClient.earn(anyLong(), eq(order.getOrderNo()), any(), anyInt()))
                .thenReturn(Result.ok(new BeansEarnedDTO(true, 30, "GREEN")));
        rewardsCreditor.retryPending();
        rewardsCreditor.retryPending();
        assertThat(orderMapper.selectById(order.getId()).getBeansEarned()).isEqualTo(30);
        verify(rewardsClient, times(2)).earn(anyLong(), eq(order.getOrderNo()), any(), anyInt());
    }

    @Test
    void customersWhoHaveNotJoinedAreNotRetried() {
        Order order = readyOrder();
        when(rewardsClient.earn(anyLong(), eq(order.getOrderNo()), any(), anyInt()))
                .thenReturn(Result.ok(BeansEarnedDTO.notMember()));

        assertThat(lifecycle.pickup(order.getOrderNo(), order.getPickupCode()).beansEarned()).isZero();
        rewardsCreditor.retryPending();
        verify(rewardsClient, times(1)).earn(anyLong(), eq(order.getOrderNo()), any(), anyInt());
    }

    // ---------------------------------------------------------------- event bean boost (BR-19)

    @Test
    void aDoubleBeansDayIsRecordedAtPaymentAndUsedAtPickup() {
        Order order = createdOrder();
        when(userClient.deductBalance(order.getUserId(), PAID_AMOUNT)).thenReturn(Result.ok(true));
        when(promoClient.boost()).thenReturn(Result.ok(200));
        when(rewardsClient.earn(order.getUserId(), order.getOrderNo(), PAID_AMOUNT, 200))
                .thenReturn(Result.ok(new BeansEarnedDTO(true, 60, "GREEN")));

        OrderVO paid = lifecycle.pay(order.getOrderNo(), order.getUserId());
        assertThat(paid.beanBoost()).isEqualTo(200);

        // The event may be over by pickup: the boost recorded at payment still applies.
        when(promoClient.boost()).thenReturn(Result.ok(100));
        markReady(order);
        OrderVO picked = lifecycle.pickup(order.getOrderNo(), orderMapper.selectById(order.getId()).getPickupCode());
        assertThat(picked.beansEarned()).isEqualTo(60);
        verify(rewardsClient).earn(order.getUserId(), order.getOrderNo(), PAID_AMOUNT, 200);
    }

    @Test
    void paymentGoesThroughWithoutBoostWhenPromoIsDown() {
        Order order = createdOrder();
        when(userClient.deductBalance(order.getUserId(), PAID_AMOUNT)).thenReturn(Result.ok(true));
        when(promoClient.boost()).thenReturn(Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), "down"));

        OrderVO paid = lifecycle.pay(order.getOrderNo(), order.getUserId());

        assertThat(paid.status()).isEqualTo(PAID.name());
        assertThat(paid.pickupCode()).isNotNull();
        assertThat(paid.beanBoost()).isEqualTo(100);
    }

    private Order createdOrder() {
        Order order = paidOrder(LocalDateTime.now(), 1);
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .set(Order::getStatus, CREATED.name())
                .set(Order::getPickupCode, null)
                .set(Order::getPayTime, null));
        return orderMapper.selectById(order.getId());
    }

    private void markReady(Order order) {
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .set(Order::getStatus, READY.name()));
    }

    private Order readyOrder() {
        Order order = paidOrder(LocalDateTime.now(), 1);
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .set(Order::getStatus, READY.name()));
        return orderMapper.selectById(order.getId());
    }

    private OrderProgressVO progress(Order order) {
        return orders.getDetail(order.getOrderNo(), order.getUserId(), "CUSTOMER").progress();
    }

    private String status(Order order) {
        return orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, order.getOrderNo())).getStatus();
    }

    /** A PAID order with a coupon and one Americano line per quantity, for its own user. */
    private Order paidOrder(LocalDateTime payTime, int... quantities) {
        int n = SEQ.incrementAndGet();
        Order order = new Order();
        order.setOrderNo("TEST" + System.nanoTime() + n);
        order.setUserId(1000L + n);
        order.setStatus(PAID.name());
        order.setTotalAmount(PAID_AMOUNT);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setPayAmount(PAID_AMOUNT);
        order.setCouponId(COUPON);
        order.setPickupCode(String.format("T%03d", n));
        order.setCreateTime(payTime.minusMinutes(1));
        order.setUpdateTime(payTime);
        order.setPayTime(payTime);
        orderMapper.insert(order);
        for (int quantity : quantities) {
            OrderItem item = new OrderItem();
            item.setOrderId(order.getId());
            item.setDrinkId(3L);
            item.setDrinkName("Americano");
            item.setDrinkNameZh("美式");
            item.setOptions("[]");
            item.setPrice(new BigDecimal("22.00"));
            item.setQuantity(quantity);
            item.setSubTotal(new BigDecimal("22.00").multiply(BigDecimal.valueOf(quantity)));
            orderItemMapper.insert(item);
        }
        return order;
    }
}
