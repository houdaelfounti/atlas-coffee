package com.atlas.order.service;

import com.atlas.order.dto.PlaceOrderRequest;
import com.atlas.order.vo.OrderVO;
import com.atlas.order.vo.PlaceOrderVO;

import java.util.List;

public interface OrderService {

    PlaceOrderVO place(Long userId, PlaceOrderRequest request);

    List<OrderVO> listMine(Long userId);

    /** Owner sees their own order; a BARISTA sees any order. */
    OrderVO getDetail(String orderNo, Long userId, String role);
}
