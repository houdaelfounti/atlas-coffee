package com.atlas.order.dto;

import com.atlas.common.dto.OrderItemRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/** Body of POST /order/place. The user comes from the X-User-Id header, never from here. */
@Data
public class PlaceOrderRequest {

    @NotEmpty
    private List<@Valid OrderItemRequest> items;

    /** Optional, one coupon per order (BR-05). */
    private Long couponId;
}
