package com.atlas.order.service.impl;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.atlas.common.dto.CouponDTO;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.enums.OrderStatus;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.order.client.CouponClient;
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
import com.atlas.order.service.support.OrderAssembler;
import com.atlas.order.service.support.StoreClock;
import com.atlas.order.vo.OrderVO;
import com.atlas.order.vo.PlaceOrderVO;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private static final String SERVICE_USER = "service-user";
    private static final String SERVICE_MENU = "service-menu";
    private static final String ROLE_BARISTA = "BARISTA";
    private static final String USER_FROZEN = "FROZEN";

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final UserClient userClient;
    private final CouponClient couponClient;
    private final MenuClient menuClient;
    private final StoreClock storeClock;
    private final OrderProperties orderProperties;
    private final TransactionTemplate transactionTemplate;
    private final OrderAssembler assembler;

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

        // 3. Every drink is validated and priced by service-menu, never by the client (BR-02, BR-04).
        List<PricedItem> priced = Remote.call(SERVICE_MENU, () -> menuClient.prices(lines));
        BigDecimal subtotal = priced.stream()
                .map(PricedItem::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        // 4. Optional coupon (BR-05). The discount never exceeds the subtotal (BR-06).
        Long couponId = request.getCouponId();
        CouponDTO coupon = null;
        BigDecimal discount = BigDecimal.ZERO.setScale(2);
        if (couponId != null) {
            coupon = Remote.call(SERVICE_USER, () -> couponClient.validate(userId, couponId, subtotal));
            discount = coupon.getDiscountAmount().min(subtotal);
        }
        BigDecimal payAmount = subtotal.subtract(discount).max(BigDecimal.ZERO);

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
            List<OrderItem> items = priced.stream().map(this::newItem).toList();
            transactionTemplate.executeWithoutResult(tx -> {
                orderMapper.insert(order);
                items.forEach(item -> {
                    item.setOrderId(order.getId());
                    orderItemMapper.insert(item);
                });
            });
            log.info("Order {} CREATED for user {}: subtotal {}, discount {}, pay {}",
                    order.getOrderNo(), userId, subtotal, discount, payAmount);

            return new PlaceOrderVO(
                    assembler.toVO(order, items),
                    new PlaceOrderVO.UserSummary(user.getId(), user.getUsername(), user.getWalletBalance()),
                    coupon == null ? null
                            : new PlaceOrderVO.CouponSummary(coupon.getId(), coupon.getCode(), discount));
        } catch (RuntimeException e) {
            compensate(lines, couponUsed ? couponId : null, e);
            throw e;
        }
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
        if (order == null || (!order.getUserId().equals(userId) && !ROLE_BARISTA.equals(role))) {
            throw new BizException(ResultCode.NOT_FOUND, "Order not found");
        }
        return assembler.toVO(order);
    }

    // ---------------------------------------------------------------- rules

    /** Same drink and size twice in one request counts as one line, so the per-line limit can't be dodged. */
    private List<OrderItemRequest> mergeLines(List<OrderItemRequest> items) {
        Map<String, OrderItemRequest> merged = new LinkedHashMap<>();
        for (OrderItemRequest item : items) {
            OrderItemRequest line = new OrderItemRequest();
            line.setDrinkId(item.getDrinkId());
            line.setSize(item.getSize().trim().toUpperCase());
            line.setQuantity(item.getQuantity());
            merged.merge(line.getDrinkId() + ":" + line.getSize(), line, (a, b) -> {
                a.setQuantity(a.getQuantity() + b.getQuantity());
                return a;
            });
        }
        return new ArrayList<>(merged.values());
    }

    /** BR-03 */
    private void checkQuantityLimits(List<OrderItemRequest> lines) {
        int total = 0;
        for (OrderItemRequest line : lines) {
            if (line.getQuantity() > orderProperties.getMaxCupsPerLine()) {
                throw new BizException(ResultCode.QUANTITY_LIMIT_EXCEEDED,
                        "At most " + orderProperties.getMaxCupsPerLine() + " cups of the same drink per order");
            }
            total += line.getQuantity();
        }
        if (total > orderProperties.getMaxCupsPerOrder()) {
            throw new BizException(ResultCode.QUANTITY_LIMIT_EXCEEDED,
                    "At most " + orderProperties.getMaxCupsPerOrder() + " cups per order");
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

    private OrderItem newItem(PricedItem p) {
        OrderItem item = new OrderItem();
        item.setDrinkId(p.getDrinkId());
        item.setDrinkName(p.getName());
        item.setSize(p.getSize());
        item.setPrice(p.getPrice());
        item.setQuantity(p.getQuantity());
        item.setSubTotal(p.getLineTotal());
        return item;
    }
}
