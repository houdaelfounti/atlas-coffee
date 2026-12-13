package com.atlas.assistant.support;

import com.atlas.assistant.support.dto.NewTicketRequest;
import com.atlas.assistant.support.dto.TicketReplyRequest;
import com.atlas.assistant.support.vo.TicketVO;
import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Support requests. Customers see only their own (others look missing); staff endpoints need role BARISTA.
 * Reached as /api/assistant/tickets/... through the gateway.
 */
@RestController
@RequestMapping("/assistant/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService tickets;

    @PostMapping
    public Result<TicketVO> open(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                 @Valid @RequestBody NewTicketRequest request) {
        return Result.ok(tickets.open(Caller.requireUser(userId), request));
    }

    @GetMapping("/my")
    public Result<List<TicketVO>> mine(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(tickets.mine(Caller.requireUser(userId)));
    }

    @PostMapping("/{ticketNo}/messages")
    public Result<TicketVO> customerReply(@PathVariable String ticketNo,
                                          @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                          @Valid @RequestBody TicketReplyRequest request) {
        return Result.ok(tickets.customerReply(Caller.requireUser(userId), ticketNo, request.message()));
    }

    @PostMapping("/{ticketNo}/read")
    public Result<Void> markRead(@PathVariable String ticketNo,
                                 @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        tickets.markRead(Caller.requireUser(userId), ticketNo);
        return Result.ok();
    }

    @PostMapping("/{ticketNo}/close")
    public Result<TicketVO> close(@PathVariable String ticketNo,
                                  @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                  @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(tickets.close(Caller.requireUser(userId), Caller.ROLE_BARISTA.equals(role), ticketNo));
    }

    // ---------------------------------------------------------------- staff

    @GetMapping("/inbox")
    public Result<List<TicketVO>> inbox(@RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role,
                                        @RequestParam(defaultValue = "ACTIVE") String status) {
        Caller.requireBarista(role);
        return Result.ok(tickets.inbox(status));
    }

    @GetMapping("/inbox/count")
    public Result<Map<String, Long>> openCount(@RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(Map.of("open", tickets.openCount()));
    }

    @PostMapping("/{ticketNo}/reply")
    public Result<TicketVO> staffReply(@PathVariable String ticketNo,
                                       @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                       @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role,
                                       @Valid @RequestBody TicketReplyRequest request) {
        Caller.requireBarista(role);
        return Result.ok(tickets.staffReply(Caller.requireUser(userId), ticketNo, request.message()));
    }
}
