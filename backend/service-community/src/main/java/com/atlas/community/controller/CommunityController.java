package com.atlas.community.controller;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import com.atlas.community.feed.CommunityService;
import com.atlas.community.feed.dto.HideRequest;
import com.atlas.community.feed.dto.NewPostRequest;
import com.atlas.community.feed.dto.ReportRequest;
import com.atlas.community.feed.dto.TextRequest;
import com.atlas.community.feed.vo.CommentVO;
import com.atlas.community.feed.vo.LikeVO;
import com.atlas.community.feed.vo.ModerationItemVO;
import com.atlas.community.feed.vo.PostPageVO;
import com.atlas.community.feed.vo.PostVO;
import com.atlas.community.feed.vo.SpaceVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Coffee spaces, reached as /api/community/... through the gateway (every path needs a login). The
 * caller comes from the gateway's X-User-Id / X-User-Role headers; role BARISTA is staff.
 */
@RestController
@RequestMapping("/community")
@RequiredArgsConstructor
public class CommunityController {

    private final CommunityService community;

    // ---------------------------------------------------------------- spaces

    @GetMapping("/spaces")
    public Result<List<SpaceVO>> spaces(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(community.spaces(Caller.requireUser(userId)));
    }

    @GetMapping("/spaces/{key}")
    public Result<SpaceVO> space(@PathVariable String key,
                                 @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(community.space(Caller.requireUser(userId), key));
    }

    @PostMapping("/spaces/{key}/join")
    public Result<SpaceVO> join(@PathVariable String key,
                                @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(community.join(Caller.requireUser(userId), key));
    }

    @PostMapping("/spaces/{key}/leave")
    public Result<SpaceVO> leave(@PathVariable String key,
                                 @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(community.leave(Caller.requireUser(userId), key));
    }

    // ---------------------------------------------------------------- posts

    @GetMapping("/spaces/{key}/posts")
    public Result<PostPageVO> feed(@PathVariable String key,
                                   @RequestParam(required = false) Long before,
                                   @RequestParam(required = false) Integer limit,
                                   @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                   @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(community.feed(Caller.requireUser(userId), staff(role), key, before, limit));
    }

    @PostMapping("/spaces/{key}/posts")
    public Result<PostVO> publish(@PathVariable String key,
                                  @Valid @RequestBody NewPostRequest request,
                                  @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                  @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(community.publish(Caller.requireUser(userId), staff(role), key, request));
    }

    @GetMapping("/posts/{id}")
    public Result<PostVO> post(@PathVariable Long id,
                               @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                               @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(community.post(Caller.requireUser(userId), staff(role), id));
    }

    @PostMapping("/posts/{id}/delete")
    public Result<Void> delete(@PathVariable Long id,
                               @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                               @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        community.delete(Caller.requireUser(userId), staff(role), id);
        return Result.ok();
    }

    @PostMapping("/posts/{id}/like")
    public Result<LikeVO> like(@PathVariable Long id,
                               @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                               @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(community.like(Caller.requireUser(userId), staff(role), id));
    }

    @PostMapping("/posts/{id}/unlike")
    public Result<LikeVO> unlike(@PathVariable Long id,
                                 @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                 @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(community.unlike(Caller.requireUser(userId), staff(role), id));
    }

    @PostMapping("/posts/{id}/report")
    public Result<Void> report(@PathVariable Long id,
                               @Valid @RequestBody(required = false) ReportRequest request,
                               @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                               @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        community.report(Caller.requireUser(userId), staff(role), id, request == null ? null : request.reason());
        return Result.ok();
    }

    // ---------------------------------------------------------------- comments

    @GetMapping("/posts/{id}/comments")
    public Result<List<CommentVO>> comments(@PathVariable Long id,
                                            @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                            @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(community.comments(Caller.requireUser(userId), staff(role), id));
    }

    @PostMapping("/posts/{id}/comments")
    public Result<CommentVO> comment(@PathVariable Long id,
                                     @Valid @RequestBody TextRequest request,
                                     @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                     @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(community.comment(Caller.requireUser(userId), staff(role), id, request.text()));
    }

    @PostMapping("/comments/{id}/delete")
    public Result<Void> deleteComment(@PathVariable Long id,
                                      @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                      @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        community.deleteComment(Caller.requireUser(userId), staff(role), id);
        return Result.ok();
    }

    // ---------------------------------------------------------------- staff

    @GetMapping("/moderation")
    public Result<List<ModerationItemVO>> moderation(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                                     @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(community.moderation(Caller.requireUser(userId)));
    }

    @PostMapping("/posts/{id}/hide")
    public Result<PostVO> hide(@PathVariable Long id,
                               @Valid @RequestBody(required = false) HideRequest request,
                               @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                               @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(community.hide(Caller.requireUser(userId), id, request == null ? null : request.note()));
    }

    @PostMapping("/posts/{id}/restore")
    public Result<PostVO> restore(@PathVariable Long id,
                                  @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                  @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(community.restore(Caller.requireUser(userId), id));
    }

    private static boolean staff(String role) {
        return Caller.ROLE_BARISTA.equals(role);
    }
}
