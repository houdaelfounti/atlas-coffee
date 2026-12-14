package com.atlas.order.controller;

import com.atlas.common.result.Result;
import com.atlas.order.service.support.StoreClock;
import com.atlas.order.vo.StoreStatusVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class StoreController {

    private final StoreClock storeClock;

    /** Current opening hours (from Nacos Config when set there) and whether orders are accepted now. */
    @GetMapping("/store")
    public Result<StoreStatusVO> store() {
        return Result.ok(storeClock.status());
    }
}
