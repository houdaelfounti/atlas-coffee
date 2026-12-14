package com.atlas.order.service;

import com.atlas.common.dto.AppliedOfferDTO;
import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.CouponDTO;
import com.atlas.common.dto.FlashClaimDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OfferGiftDTO;
import com.atlas.common.dto.OfferHintDTO;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.order.client.CouponClient;
import com.atlas.order.client.FlashClient;
import com.atlas.order.client.MenuClient;
import com.atlas.order.client.PromoClient;
import com.atlas.order.client.RewardsClient;
import com.atlas.order.client.UserClient;
import com.atlas.order.dto.PlaceOrderRequest;
import com.atlas.order.entity.Order;
import com.atlas.order.entity.OrderItem;
import com.atlas.order.mapper.OrderItemMapper;
import com.atlas.order.mapper.OrderMapper;
import com.atlas.order.service.support.FlashReleaser;
import com.atlas.order.service.support.OrderAssembler;
import com.atlas.order.service.support.RewardsCreditor;
import com.atlas.order.vo.OrderProgressVO;
import com.atlas.order.vo.OrderVO;
import com.atlas.order.vo.PlaceOrderVO;
import com.atlas.order.vo.QuoteVO;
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
import java.util.Map;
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
 * wait estimate; rewards at pickup; and offers when an order is placed (prices from the mocked menu, offers
 * from the mocked promo service). Runs on the embedded H2 with the other services mocked: no Nacos, Redis or
 * MySQL needed. The store is open all day here, so the tests also pass in the evening.
 */
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.sentinel.enabled=false",
        "atlas.order.timeout-scan-interval-ms=3600000",
        "atlas.order.prep-seconds-per-item=60",
        "atlas.store.open-hour=0",
        "atlas.store.close-hour=24",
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
    @MockBean
    private FlashClient flashClient;
    @Autowired
    private FlashReleaser flashReleaser;
    @Autowired
    private RewardsCreditor rewardsCreditor;
    @Autowired
    private OrderAssembler assembler;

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

    // ---------------------------------------------------------------- offers (BR-20 to BR-23)

    @Test
    void offersComeOffBeforeTheCouponWhoseMinimumSpendCountsWhatIsLeft() {
        long user = customer();
        pricesAre(americanoLarge(), croissant());                       // 26 + 15 = 41
        when(promoClient.quoteOffers(anyList())).thenReturn(Result.ok(studySession(null)));
        when(couponClient.validate(eq(user), eq(COUPON), any())).thenReturn(Result.ok(tenOff(user)));
        when(couponClient.use(user, COUPON)).thenReturn(Result.ok(true));

        PlaceOrderVO placed = orders.place(user, request(COUPON));

        OrderVO order = placed.order();
        assertThat(placed.offersUnavailable()).isFalse();
        assertThat(order.totalAmount()).isEqualByComparingTo("41.00");
        assertThat(order.offerDiscount()).isEqualByComparingTo("6.00");
        assertThat(order.discountAmount()).isEqualByComparingTo("10.00");
        assertThat(order.payAmount()).isEqualByComparingTo("25.00");
        // The coupon's minimum spend is checked against 41 - 6 = 35 (BR-21).
        verify(couponClient).validate(eq(user), eq(COUPON), argThat(a -> a.compareTo(new BigDecimal("35.00")) == 0));
        // service-promo got service-menu's prices and categories, never anything from the client.
        verify(promoClient).quoteOffers(argThat(lines -> lines.size() == 2
                && lines.get(0).getCategory().equals("COFFEE")
                && lines.get(0).getUnitPrice().compareTo(new BigDecimal("26.00")) == 0));
        // The receipt keeps the offer, also when read back later.
        assertThat(orders.getDetail(order.orderNo(), user, "CUSTOMER").offers())
                .extracting(AppliedOfferDTO::getCode).containsExactly("STUDY");
    }

    @Test
    void whenPromoIsDownTheOrderGoesThroughAtFullPrice() {
        long user = customer();
        pricesAre(americanoLarge(), croissant());
        when(promoClient.quoteOffers(anyList()))
                .thenReturn(Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), "The promotions service is unavailable"));

        PlaceOrderVO placed = orders.place(user, request(null));

        assertThat(placed.offersUnavailable()).isTrue();
        assertThat(placed.order().status()).isEqualTo(CREATED.name());
        assertThat(placed.order().offerDiscount()).isEqualByComparingTo("0");
        assertThat(placed.order().payAmount()).isEqualByComparingTo("41.00");
        assertThat(placed.order().gift()).isNull();
    }

    @Test
    void aQuoteReservesNothing() {
        long user = customer();
        pricesAre(americanoLarge(), croissant());
        OfferQuoteDTO offers = studySession(null);
        offers.getHints().add(new OfferHintDTO("PAIR", text("Bring a Friend"), text("a grown-up drink")));
        when(promoClient.quoteOffers(anyList())).thenReturn(Result.ok(offers));

        QuoteVO quote = orders.quote(user, request(null));

        assertThat(quote.subtotal()).isEqualByComparingTo("41.00");
        assertThat(quote.offerDiscount()).isEqualByComparingTo("6.00");
        assertThat(quote.total()).isEqualByComparingTo("35.00");
        assertThat(quote.hints()).extracting(OfferHintDTO::getOfferCode).containsExactly("PAIR");
        assertThat(quote.offersUnavailable()).isFalse();
        verify(menuClient, never()).deductStock(anyList());
        verifyNoInteractions(couponClient, userClient);
    }

    @Test
    void theGiftCouponIsIssuedAtPickupOnce() {
        Order order = readyOrderWithGift();
        when(rewardsClient.earn(anyLong(), eq(order.getOrderNo()), any(), anyInt()))
                .thenReturn(Result.ok(new BeansEarnedDTO(true, 30, "GREEN")));
        when(rewardsClient.grant(any())).thenReturn(Result.ok(new GrantDTO(0, giftCoupon(order.getUserId(), 77L), 80, false)));

        OrderVO picked = lifecycle.pickup(order.getOrderNo(), order.getPickupCode());

        assertThat(picked.gift().state()).isEqualTo("GIVEN");
        assertThat(orderMapper.selectById(order.getId()).getGiftCouponId()).isEqualTo(77L);
        rewardsCreditor.retryPending();
        verify(rewardsClient, times(1)).grant(argThat(r -> r.getRef().equals("offer:" + order.getOrderNo())
                && r.getCouponCode().equals("NEXT5") && r.getBeans() == 0
                && r.getCouponDiscount().compareTo(new BigDecimal("5.00")) == 0 && r.getCouponValidDays() == 7));
    }

    @Test
    void aGiftWaitsForServiceUserAndIsNotForNonMembers() {
        Order member = readyOrderWithGift();
        Order stranger = readyOrderWithGift();
        when(rewardsClient.earn(anyLong(), anyString(), any(), anyInt()))
                .thenReturn(Result.ok(new BeansEarnedDTO(true, 30, "GREEN")));
        when(rewardsClient.grant(argThat(r -> r != null && r.getUserId().equals(member.getUserId()))))
                .thenReturn(Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), "The user service is unavailable"));
        when(rewardsClient.grant(argThat(r -> r != null && r.getUserId().equals(stranger.getUserId()))))
                .thenReturn(Result.fail(ResultCode.NOT_A_MEMBER.getCode(), "Join Atlas Rewards first"));

        assertThat(lifecycle.pickup(member.getOrderNo(), member.getPickupCode()).gift().state()).isEqualTo("PENDING");
        assertThat(lifecycle.pickup(stranger.getOrderNo(), stranger.getPickupCode()).gift().state()).isEqualTo("SKIPPED");

        // service-user is back: the retry job issues the member's coupon; the stranger is not asked again.
        doReturn(Result.ok(new GrantDTO(0, giftCoupon(member.getUserId(), 78L), 80, false)))
                .when(rewardsClient).grant(argThat(r -> r != null && r.getUserId().equals(member.getUserId())));
        rewardsCreditor.retryPending();
        assertThat(orderMapper.selectById(member.getId()).getGiftState()).isEqualTo("GIVEN");
        verify(rewardsClient, times(1)).grant(argThat(r -> r != null && r.getUserId().equals(stranger.getUserId())));
    }

    // ---------------------------------------------------------------- flash drops (BR-33, BR-34)

    private static final String RUN = "coconut:20261214:1500";

    @Test
    void aWonFlashCupBecomesAnOrderAtTheDropPrice() {
        long user = customer();
        pricesAre(coconutLatte());
        when(flashClient.use(eq(RUN), eq(user), anyString())).thenReturn(Result.ok(coconutClaim()));

        OrderVO order = orders.placeFlash(user, RUN).order();

        assertThat(order.status()).isEqualTo(CREATED.name());
        assertThat(order.flash()).isTrue();
        // The menu prices the cup; the difference to the drop price is on the receipt like an offer.
        assertThat(order.totalAmount()).isEqualByComparingTo("29.00");
        assertThat(order.offerDiscount()).isEqualByComparingTo("19.10");
        assertThat(order.payAmount()).isEqualByComparingTo("9.90");
        assertThat(order.offers()).extracting(AppliedOfferDTO::getCode).containsExactly("FLASH");
        // Five minutes to pay instead of ten.
        assertThat(order.payDeadline()).isEqualTo(order.createTime().plusMinutes(5));
        // The cup was claimed for exactly this order, and one cup left the menu's stock.
        verify(flashClient).use(RUN, user, order.orderNo());
        verify(menuClient).deductStock(argThat(lines -> lines.size() == 1
                && lines.get(0).getDrinkId() == 9L && lines.get(0).getQuantity() == 1));
        verify(promoClient, never()).quoteOffers(anyList());
        verify(flashClient, never()).release(anyString(), anyLong(), anyString());
    }

    @Test
    void withoutAWonCupNoFlashOrderIsPlaced() {
        long user = customer();
        when(flashClient.use(eq(RUN), eq(user), anyString())).thenReturn(Result.fail(ResultCode.FLASH_NO_CLAIM));

        assertThatThrownBy(() -> orders.placeFlash(user, RUN))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.FLASH_NO_CLAIM.getCode());
        verify(menuClient, never()).deductStock(anyList());
        verify(flashClient, never()).release(anyString(), anyLong(), anyString());
    }

    @Test
    void aFrozenAccountGetsNoFlashOrderAndTheCupGoesBack() {
        long user = 5000L + SEQ.incrementAndGet();
        when(userClient.getById(user)).thenReturn(Result.ok(
                new UserInfoDTO(user, "frozen" + user, "CUSTOMER", "FROZEN", BigDecimal.ZERO, null)));
        when(flashClient.use(eq(RUN), eq(user), anyString())).thenReturn(Result.ok(coconutClaim()));
        when(flashClient.release(eq(RUN), eq(user), anyString())).thenReturn(Result.ok(true));

        assertThatThrownBy(() -> orders.placeFlash(user, RUN))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.USER_FROZEN.getCode());
        verify(flashClient, times(1)).release(eq(RUN), eq(user), anyString());
        verify(menuClient, never()).deductStock(anyList());
    }

    @Test
    void aCancelledFlashOrderReturnsItsCupOnceAndARetryFinishesTheJob() {
        long user = customer();
        pricesAre(coconutLatte());
        when(flashClient.use(eq(RUN), eq(user), anyString())).thenReturn(Result.ok(coconutClaim()));
        String no = orders.placeFlash(user, RUN).order().orderNo();
        // service-flash is down when the customer cancels: the order is cancelled anyway, the cup is owed.
        doReturn(Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), "The flash sale service is unavailable"))
                .when(flashClient).release(RUN, user, no);

        lifecycle.cancel(no, user);

        assertThat(byNo(no).getStatus()).isEqualTo(CANCELLED.name());
        assertThat(byNo(no).getFlashRelease()).isEqualTo(FlashReleaser.PENDING);
        doReturn(Result.ok(true)).when(flashClient).release(RUN, user, no);
        assertThat(flashReleaser.retryPending()).isEqualTo(1);
        assertThat(byNo(no).getFlashRelease()).isEqualTo(FlashReleaser.DONE);
        // Nothing left to retry, and a second cancel changes nothing (BR-12).
        assertThat(flashReleaser.retryPending()).isZero();
        assertThatThrownBy(() -> lifecycle.cancel(no, user)).isInstanceOf(BizException.class);
        verify(flashClient, times(2)).release(RUN, user, no);
    }

    @Test
    void anUnpaidFlashOrderExpiresAfterFiveMinutesAndANormalOneDoesNot() {
        long user = customer();
        pricesAre(coconutLatte());
        when(flashClient.use(eq(RUN), eq(user), anyString())).thenReturn(Result.ok(coconutClaim()));
        when(flashClient.release(eq(RUN), eq(user), anyString())).thenReturn(Result.ok(true));
        String flashNo = orders.placeFlash(user, RUN).order().orderNo();
        Order normal = createdOrder();
        LocalDateTime sixMinutesAgo = LocalDateTime.now().minusMinutes(6);
        for (String no : List.of(flashNo, normal.getOrderNo())) {
            orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                    .eq(Order::getOrderNo, no)
                    .set(Order::getCreateTime, sixMinutesAgo));
        }

        lifecycle.cancelExpired();

        assertThat(byNo(flashNo).getStatus()).isEqualTo(CANCELLED.name());
        assertThat(byNo(flashNo).getFlashRelease()).isEqualTo(FlashReleaser.DONE);
        assertThat(byNo(normal.getOrderNo()).getStatus()).isEqualTo(CREATED.name());
        verify(flashClient, times(1)).release(RUN, user, flashNo);
    }

    private Order byNo(String orderNo) {
        return orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
    }

    private static PricedItem coconutLatte() {
        return new PricedItem(9L, "SIGNATURE", text("Coconut Latte"), List.of(), new BigDecimal("29.00"), 1, new BigDecimal("29.00"));
    }

    private static FlashClaimDTO coconutClaim() {
        return new FlashClaimDTO("coconut", RUN, text("Coconut Latte for ¥9.9"), 9L, Map.of(), new BigDecimal("9.90"));
    }

    private long customer() {
        long user = 5000L + SEQ.incrementAndGet();
        when(userClient.getById(user)).thenReturn(Result.ok(
                new UserInfoDTO(user, "test" + user, "CUSTOMER", "ACTIVE", new BigDecimal("100.00"), null)));
        when(menuClient.deductStock(anyList())).thenReturn(Result.ok(true));
        return user;
    }

    private void pricesAre(PricedItem... items) {
        when(menuClient.prices(anyList())).thenReturn(Result.ok(List.of(items)));
    }

    private static PlaceOrderRequest request(Long couponId) {
        PlaceOrderRequest request = new PlaceOrderRequest();
        request.setItems(List.of(line(3L, Map.of("SIZE", "L")), line(22L, null)));
        request.setCouponId(couponId);
        return request;
    }

    private static OrderItemRequest line(long drinkId, Map<String, String> options) {
        OrderItemRequest line = new OrderItemRequest();
        line.setDrinkId(drinkId);
        line.setQuantity(1);
        line.setOptions(options);
        return line;
    }

    private static PricedItem americanoLarge() {
        return new PricedItem(3L, "COFFEE", text("Americano"), List.of(), new BigDecimal("26.00"), 1, new BigDecimal("26.00"));
    }

    private static PricedItem croissant() {
        return new PricedItem(22L, "BAKERY", text("Butter Croissant"), List.of(), new BigDecimal("15.00"), 1, new BigDecimal("15.00"));
    }

    private static OfferQuoteDTO studySession(OfferGiftDTO gift) {
        return new OfferQuoteDTO(new ArrayList<>(List.of(new AppliedOfferDTO("STUDY", text("Study Session"), 1,
                new BigDecimal("6.00")))), new BigDecimal("6.00"), gift, new ArrayList<>());
    }

    private static CouponDTO tenOff(long user) {
        CouponDTO coupon = new CouponDTO();
        coupon.setId(COUPON);
        coupon.setUserId(user);
        coupon.setCode("WELCOME10");
        coupon.setDiscountAmount(new BigDecimal("10.00"));
        coupon.setMinSpend(new BigDecimal("30.00"));
        coupon.setStatus("UNUSED");
        return coupon;
    }

    private static CouponDTO giftCoupon(long user, long id) {
        CouponDTO coupon = tenOff(user);
        coupon.setId(id);
        coupon.setCode("NEXT5");
        coupon.setDiscountAmount(new BigDecimal("5.00"));
        coupon.setMinSpend(new BigDecimal("25.00"));
        return coupon;
    }

    /** A READY order that earned the Bring a Friend coupon when it was placed. */
    private Order readyOrderWithGift() {
        Order order = readyOrder();
        OfferGiftDTO gift = new OfferGiftDTO("PAIR", text("Bring a Friend"), "NEXT5", text("¥5 off your next visit"),
                new BigDecimal("5.00"), new BigDecimal("25.00"), 7);
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .set(Order::getGift, assembler.writeGift(gift))
                .set(Order::getGiftState, "PENDING"));
        return orderMapper.selectById(order.getId());
    }

    private static LocalizedText text(String en) {
        return new LocalizedText(en, en);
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
