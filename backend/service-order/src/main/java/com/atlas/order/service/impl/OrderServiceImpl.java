package com.atlas.order.service.impl;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.atlas.common.dto.AppliedOfferDTO;
import com.atlas.common.dto.CouponDTO;
import com.atlas.common.dto.FlashClaimDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.enums.OrderStatus;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.order.client.CouponClient;
import com.atlas.order.client.FlashClient;
import com.atlas.order.client.MenuClient;
import com.atlas.order.client.Remote;
import com.atlas.order.client.UserClient;
import com.atlas.order.config.OrderProperties;
import com.atlas.order.config.SentinelRules;
import com.atlas.order.dto.PlaceOrderRequest;
import com.atlas.order.entity.Order;
import com.atlas.order.entity.OrderItem;
import com.atlas.order.mapper.OrderItemMapper;
import com.atlas.order.mapper.OrderMapper;
import com.atlas.order.service.OrderService;
import com.atlas.order.service.support.FlashReleaser;
import com.atlas.order.service.support.OfferPricing;
import com.atlas.order.service.support.OrderAssembler;
import com.atlas.order.service.support.StoreClock;
import com.atlas.order.vo.OrderVO;
import com.atlas.order.vo.PlaceOrderVO;
import com.atlas.order.vo.QuoteVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private static final String SERVICE_USER = "service-user";
    private static final String SERVICE_MENU = "service-menu";
    private static final String SERVICE_FLASH = "service-flash";
    private static final String FLASH_CODE = "FLASH";
    private static final LocalizedText FLASH_NAME = new LocalizedText("Flash Drop", "限时秒杀");
    private static final String ROLE_BARISTA = "BARISTA";
    private static final String USER_FROZEN = "FROZEN";
    private static final String GIFT_PENDING = "PENDING";

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final UserClient userClient;
    private final CouponClient couponClient;
    private final MenuClient menuClient;
    private final StoreClock storeClock;
    private final OrderProperties orderProperties;
    private final TransactionTemplate transactionTemplate;
    private final OrderAssembler assembler;
    private final OfferPricing offerPricing;
    private final FlashClient flashClient;
    private final FlashReleaser flashReleaser;

    /**
     * Core flow (CLAUDE.md 8.3). Checks run first and change nothing; side effects come last
     * (stock, then coupon, then the local insert) and are undone in reverse order if a later step fails.
     * No distributed transaction: a crash between a deduction and its compensation is a known limitation.
     * Guarded by a Sentinel flow rule (resource "placeOrder", QPS from atlas.sentinel.place-order-qps):
     * requests above the limit go to {@link #placeBlocked} and change nothing.
     */
    @Override
    @SentinelResource(value = SentinelRules.PLACE_ORDER, blockHandler = "placeBlocked",
            exceptionsToIgnore = BizException.class)
    public PlaceOrderVO place(Long userId, PlaceOrderRequest request) {
        // 1. Local checks: cheap, nothing to undo.
        List<OrderItemRequest> lines = mergeLines(request.getItems());
        checkQuantityLimits(lines);
        storeClock.requireOpen();

        // 2. The user must exist and be ACTIVE (BR-07).
        UserInfoDTO user = Remote.call(SERVICE_USER, () -> userClient.getById(userId));
        if (USER_FROZEN.equals(user.getStatus())) {
            throw new BizException(ResultCode.USER_FROZEN);
        }

        // 3. Every drink is validated and priced by service-menu, never by the client (BR-02, BR-04),
        //    then service-promo applies the best combos (BR-20); without an answer, full price (BR-22).
        Priced priced = price(lines, "Order for user " + userId);
        BigDecimal subtotal = priced.subtotal();
        BigDecimal offerDiscount = priced.offerDiscount();
        BigDecimal afterOffers = subtotal.subtract(offerDiscount);

        // 4. Optional coupon (BR-05) after the offers: its minimum spend counts what is left to pay (BR-21).
        //    The discount never exceeds that amount (BR-06).
        Long couponId = request.getCouponId();
        CouponDTO coupon = null;
        BigDecimal discount = BigDecimal.ZERO.setScale(2);
        if (couponId != null) {
            coupon = Remote.call(SERVICE_USER, () -> couponClient.validate(userId, couponId, afterOffers));
            discount = coupon.getDiscountAmount().min(afterOffers);
        }
        BigDecimal payAmount = afterOffers.subtract(discount).max(BigDecimal.ZERO);

        // 5. Side effects. Stock deduction is all-or-nothing inside service-menu.
        Remote.call(SERVICE_MENU, () -> menuClient.deductStock(lines));
        boolean couponUsed = false;
        try {
            if (couponId != null) {
                Boolean used = Remote.call(SERVICE_USER, () -> couponClient.use(userId, couponId));
                if (!Boolean.TRUE.equals(used)) {
                    // Someone used it between validate and use (e.g. two orders at once).
                    throw new BizException(ResultCode.COUPON_INVALID, "Coupon has already been used");
                }
                couponUsed = true;
            }

            Order order = newOrder(userId, couponId, subtotal, discount, payAmount);
            OfferQuoteDTO offers = priced.offers();
            order.setOfferDiscount(offerDiscount);
            if (offers != null) {
                order.setOffers(assembler.writeOffers(offers.getApplied()));
                order.setGift(assembler.writeGift(offers.getGift()));
                order.setGiftState(offers.getGift() == null ? null : GIFT_PENDING);
            }
            List<OrderItem> items = priced.items().stream().map(assembler::newItem).toList();
            transactionTemplate.executeWithoutResult(tx -> {
                orderMapper.insert(order);
                items.forEach(item -> {
                    item.setOrderId(order.getId());
                    orderItemMapper.insert(item);
                });
            });
            log.info("Order {} CREATED for user {}: subtotal {}, offers {}{}, coupon {}, pay {}{}",
                    order.getOrderNo(), userId, subtotal, offerDiscount, describeOffers(offers), discount, payAmount,
                    offers != null && offers.getGift() != null ? ", gift " + offers.getGift().getCouponCode() + " at pickup" : "");

            return new PlaceOrderVO(
                    assembler.toVO(order, items),
                    new PlaceOrderVO.UserSummary(user.getId(), user.getUsername(), user.getWalletBalance()),
                    coupon == null ? null
                            : new PlaceOrderVO.CouponSummary(coupon.getId(), coupon.getCode(), discount),
                    offers == null);
        } catch (RuntimeException e) {
            compensate(lines, couponUsed ? couponId : null, e);
            throw e;
        }
    }

    /**
     * BR-33. The crowd never gets here: service-flash already decided in Redis who won a cup, so only winners
     * place flash orders. Order of steps: the store must be open (changes nothing); the held cup becomes this
     * order's in service-flash, once; then the usual checks and side effects (account, menu price, stock, insert).
     * If anything fails after the cup was taken, the stock and the cup go back (compensation, as in place()).
     * The flash discount is recorded like an offer (menu price - drop price), so the receipt explains the price;
     * no coupon or other offer applies to the cup.
     */
    @Override
    public PlaceOrderVO placeFlash(Long userId, String instance) {
        storeClock.requireOpen();
        String orderNo = IdWorker.getIdStr();
        FlashClaimDTO claim;
        try {
            claim = Remote.call(SERVICE_FLASH, () -> flashClient.use(instance, userId, orderNo));
        } catch (BizException e) {
            if (e.getCode() == ResultCode.SERVICE_UNAVAILABLE.getCode()) {
                // The answer may have been lost after service-flash took the cup: give it back (harmless if not).
                flashReleaser.giveBack(instance, userId, orderNo);
            }
            throw e;
        }
        OrderItemRequest cup = new OrderItemRequest();
        cup.setDrinkId(claim.getDrinkId());
        cup.setQuantity(1);
        cup.setOptions(normalizeOptions(claim.getOptions()));
        List<OrderItemRequest> lines = List.of(cup);

        boolean stockTaken = false;
        try {
            UserInfoDTO user = Remote.call(SERVICE_USER, () -> userClient.getById(userId));
            if (USER_FROZEN.equals(user.getStatus())) {
                throw new BizException(ResultCode.USER_FROZEN);
            }
            List<PricedItem> items = Remote.call(SERVICE_MENU, () -> menuClient.prices(lines));
            BigDecimal menuPrice = items.stream()
                    .map(PricedItem::getLineTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal pay = claim.getPrice().min(menuPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal flashDiscount = menuPrice.subtract(pay);

            Remote.call(SERVICE_MENU, () -> menuClient.deductStock(lines));
            stockTaken = true;

            Order order = newOrder(userId, null, menuPrice, BigDecimal.ZERO.setScale(2), pay);
            order.setOrderNo(orderNo);
            order.setOfferDiscount(flashDiscount);
            order.setOffers(assembler.writeOffers(List.of(new AppliedOfferDTO(FLASH_CODE, FLASH_NAME, 1, flashDiscount))));
            order.setFlashDrop(instance);
            List<OrderItem> orderItems = items.stream().map(assembler::newItem).toList();
            transactionTemplate.executeWithoutResult(tx -> {
                orderMapper.insert(order);
                orderItems.forEach(item -> {
                    item.setOrderId(order.getId());
                    orderItemMapper.insert(item);
                });
            });
            log.info("Order {} CREATED for user {}: flash drop {}, menu {} - flash {} = pay {} (within {} min)",
                    orderNo, userId, instance, menuPrice, flashDiscount, pay, orderProperties.payMinutes(true));
            return new PlaceOrderVO(assembler.toVO(order, orderItems),
                    new PlaceOrderVO.UserSummary(user.getId(), user.getUsername(), user.getWalletBalance()),
                    null, false);
        } catch (RuntimeException e) {
            if (stockTaken) {
                compensate(lines, null, e);
            }
            if (!flashReleaser.giveBack(instance, userId, orderNo)) {
                log.error("COMPENSATION FAILED: flash cup of failed order {} (drop {}) not returned", orderNo, instance);
            }
            throw e;
        }
    }

    @Override
    public QuoteVO quote(Long userId, PlaceOrderRequest request) {
        List<OrderItemRequest> lines = mergeLines(request.getItems());
        checkQuantityLimits(lines);
        Priced priced = price(lines, "Cart quote for user " + userId);
        OfferQuoteDTO offers = priced.offers();
        return new QuoteVO(priced.subtotal(),
                offers == null ? List.of() : offers.getApplied(),
                priced.offerDiscount(),
                priced.subtotal().subtract(priced.offerDiscount()),
                offers == null ? null : offers.getGift(),
                offers == null ? List.of() : offers.getHints(),
                offers == null);
    }

    /** Sentinel block handler for {@link #place}: same parameters plus the BlockException. */
    public PlaceOrderVO placeBlocked(Long userId, PlaceOrderRequest request, BlockException e) {
        log.warn("placeOrder blocked by Sentinel flow rule for user {} ({})", userId, e.getClass().getSimpleName());
        throw new BizException(ResultCode.TOO_MANY_REQUESTS);
    }

    @Override
    public List<OrderVO> listMine(Long userId) {
        return assembler.toVOs(orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getUserId, userId)
                .orderByDesc(Order::getId)));
    }

    @Override
    public OrderVO getDetail(String orderNo, Long userId, String role) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
        // Someone else's order answers "not found" rather than "forbidden", so order numbers can't be probed.
        boolean owner = order != null && order.getUserId().equals(userId);
        if (order == null || (!owner && !ROLE_BARISTA.equals(role))) {
            throw new BizException(ResultCode.NOT_FOUND, "Order not found");
        }
        // Only the customer sees the pickup code: staff must be shown it at the counter (BR-11).
        OrderVO vo = assembler.toVO(order);
        return owner ? vo : vo.withoutPickupCode();
    }

    // ---------------------------------------------------------------- pricing

    /** Lines priced by service-menu, their subtotal and service-promo's offers (null: not available). */
    private record Priced(List<PricedItem> items, BigDecimal subtotal, OfferQuoteDTO offers) {

        BigDecimal offerDiscount() {
            return offers == null ? BigDecimal.ZERO.setScale(2) : offers.getDiscount();
        }
    }

    private Priced price(List<OrderItemRequest> lines, String forWhat) {
        List<PricedItem> items = Remote.call(SERVICE_MENU, () -> menuClient.prices(lines));
        BigDecimal subtotal = items.stream()
                .map(PricedItem::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return new Priced(items, subtotal, offerPricing.quote(items, subtotal, forWhat));
    }

    private static String describeOffers(OfferQuoteDTO offers) {
        if (offers == null) {
            return " (service-promo unavailable, full price)";
        }
        if (offers.getApplied().isEmpty()) {
            return "";
        }
        return offers.getApplied().stream()
                .map(o -> o.getCode() + (o.getTimes() > 1 ? " x" + o.getTimes() : ""))
                .collect(Collectors.joining(", ", " (", ")"));
    }

    // ---------------------------------------------------------------- rules

    /**
     * The same item with the same options twice in one request becomes one line. Option codes are
     * normalised (upper case, blanks dropped, sorted) so {"size":"l"} and {"SIZE":"L"} are one line.
     */
    private List<OrderItemRequest> mergeLines(List<OrderItemRequest> items) {
        Map<String, OrderItemRequest> merged = new LinkedHashMap<>();
        for (OrderItemRequest item : items) {
            OrderItemRequest line = new OrderItemRequest();
            line.setDrinkId(item.getDrinkId());
            line.setOptions(normalizeOptions(item.getOptions()));
            line.setQuantity(item.getQuantity());
            merged.merge(line.getDrinkId() + ":" + line.getOptions(), line, (a, b) -> {
                a.setQuantity(a.getQuantity() + b.getQuantity());
                return a;
            });
        }
        return new ArrayList<>(merged.values());
    }

    private static Map<String, String> normalizeOptions(Map<String, String> options) {
        Map<String, String> result = new TreeMap<>();
        if (options != null) {
            options.forEach((group, value) -> {
                if (group != null && value != null && !value.isBlank()) {
                    result.put(group.trim().toUpperCase(Locale.ROOT), value.trim().toUpperCase(Locale.ROOT));
                }
            });
        }
        return result;
    }

    /**
     * BR-03. The per-item limit counts every line of the same item, so it can't be dodged by choosing
     * different options (6 Large + 6 Medium Lattes are 12 Lattes).
     */
    private void checkQuantityLimits(List<OrderItemRequest> lines) {
        Map<Long, Integer> perDrink = new HashMap<>();
        int total = 0;
        for (OrderItemRequest line : lines) {
            if (perDrink.merge(line.getDrinkId(), line.getQuantity(), Integer::sum) > orderProperties.getMaxCupsPerLine()) {
                throw new BizException(ResultCode.QUANTITY_LIMIT_EXCEEDED,
                        "At most " + orderProperties.getMaxCupsPerLine() + " of the same item per order");
            }
            total += line.getQuantity();
        }
        if (total > orderProperties.getMaxCupsPerOrder()) {
            throw new BizException(ResultCode.QUANTITY_LIMIT_EXCEEDED,
                    "At most " + orderProperties.getMaxCupsPerOrder() + " items per order");
        }
    }

    // ---------------------------------------------------------------- compensation

    /** Undo in reverse order: coupon first, then stock. A failed undo is logged loudly for manual repair. */
    private void compensate(List<OrderItemRequest> lines, Long usedCouponId, RuntimeException cause) {
        log.warn("Order placement failed after stock was deducted ({}). Compensating.", cause.getMessage());
        if (usedCouponId != null) {
            try {
                Remote.call(SERVICE_USER, () -> couponClient.restore(usedCouponId));
                log.warn("Compensation: coupon {} restored", usedCouponId);
            } catch (RuntimeException e) {
                log.error("COMPENSATION FAILED: coupon {} is still USED: {}", usedCouponId, e.getMessage());
            }
        }
        try {
            Remote.call(SERVICE_MENU, () -> menuClient.restoreStock(lines));
            log.warn("Compensation: stock restored for {}", describe(lines));
        } catch (RuntimeException e) {
            log.error("COMPENSATION FAILED: stock not restored for {}: {}", describe(lines), e.getMessage());
        }
    }

    private static String describe(List<OrderItemRequest> lines) {
        return lines.stream()
                .map(l -> "drink " + l.getDrinkId() + " x" + l.getQuantity())
                .collect(Collectors.joining(", "));
    }

    // ---------------------------------------------------------------- mapping

    private Order newOrder(Long userId, Long couponId, BigDecimal subtotal, BigDecimal discount, BigDecimal pay) {
        LocalDateTime now = LocalDateTime.now();
        Order order = new Order();
        order.setOrderNo(IdWorker.getIdStr());
        order.setUserId(userId);
        order.setStatus(OrderStatus.CREATED.name());
        order.setTotalAmount(subtotal);
        order.setDiscountAmount(discount);
        order.setPayAmount(pay);
        order.setCouponId(couponId);
        order.setCreateTime(now);
        order.setUpdateTime(now);
        return order;
    }
}
