package com.atlas.flash.controller;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import com.atlas.flash.service.FlashService;
import com.atlas.flash.vo.DropVO;
import com.atlas.flash.vo.GrabVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Customer endpoints, routed by the gateway as /api/flash/drops, /api/flash/{key}/grab and /give-back. */
@RestController
@RequestMapping("/flash")
@RequiredArgsConstructor
public class FlashController {

    private final FlashService flashService;

    @GetMapping("/drops")
    public Result<List<DropVO>> drops(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(flashService.drops(Caller.requireUser(userId)));
    }

    @PostMapping("/{key}/grab")
    public Result<GrabVO> grab(@PathVariable String key,
                               @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                               @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(flashService.grab(key, Caller.requireUser(userId), role));
    }

    @PostMapping("/{key}/give-back")
    public Result<DropVO> giveBack(@PathVariable String key,
                                   @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(flashService.giveBack(key, Caller.requireUser(userId)));
    }
}
