package com.atlas.assistant.chat;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** Reached as /api/assistant/... through the gateway; the caller comes from the gateway's X-User-Id header. */
@RestController
@RequestMapping("/assistant")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping("/chat")
    public Result<ChatReply> chat(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                  @Valid @RequestBody ChatRequest request) {
        return Result.ok(chatService.chat(Caller.requireUser(userId), request));
    }

    /** Whether the language model is in use (shown in the chat header). */
    @GetMapping("/info")
    public Result<AssistantInfoVO> info(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        Caller.requireUser(userId);
        return Result.ok(chatService.info());
    }
}
