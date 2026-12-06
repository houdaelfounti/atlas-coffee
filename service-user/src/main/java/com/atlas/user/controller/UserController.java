package com.atlas.user.controller;

import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.result.Result;
import com.atlas.user.dto.LoginRequest;
import com.atlas.user.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Value("${server.port}")
    private int port;

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(userService.login(request));
    }

    @GetMapping("/{id}")
    public Result<UserInfoDTO> getById(@PathVariable Long id) {
        return Result.ok(userService.getById(id));
    }

    @GetMapping("/username/{username}")
    public Result<UserInfoDTO> getByUsername(@PathVariable String username) {
        return Result.ok(userService.getByUsername(username));
    }

    @GetMapping("/wallet/{userId}")
    public Result<BigDecimal> getBalance(@PathVariable Long userId) {
        return Result.ok(userService.getBalance(userId));
    }

    @PostMapping("/wallet/deduct")
    public Result<Boolean> deductBalance(@RequestParam Long userId, @RequestParam BigDecimal amount) {
        return Result.ok(userService.deductBalance(userId, amount));
    }

    @PostMapping("/wallet/restore")
    public Result<Boolean> restoreBalance(@RequestParam Long userId, @RequestParam BigDecimal amount) {
        return Result.ok(userService.restoreBalance(userId, amount));
    }

    /** Load-balancing demo: tells which instance answered. */
    @GetMapping("/port")
    public Result<Integer> port() {
        return Result.ok(port);
    }
}
