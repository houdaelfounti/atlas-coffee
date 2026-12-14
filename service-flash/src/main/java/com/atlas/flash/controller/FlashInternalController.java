package com.atlas.flash.controller;

import com.atlas.common.dto.FlashClaimDTO;
import com.atlas.common.result.Result;
import com.atlas.flash.service.FlashService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** For service-order only; the gateway never routes /flash/internal/**. */
@RestController
@RequestMapping("/flash/internal")
@RequiredArgsConstructor
public class FlashInternalController {

    private final FlashService flashService;

    /** The customer's held cup becomes this order's (once); 1024 if there is none any more. */
    @PostMapping("/claims/use")
    public Result<FlashClaimDTO> use(@RequestParam String instance, @RequestParam Long userId, @RequestParam String orderNo) {
        return Result.ok(flashService.use(instance, userId, orderNo));
    }

    /** The order's cup goes back to the pool; true the first time, false on any repeat. */
    @PostMapping("/claims/release")
    public Result<Boolean> release(@RequestParam String instance, @RequestParam Long userId, @RequestParam String orderNo) {
        return Result.ok(flashService.release(instance, userId, orderNo));
    }
}
