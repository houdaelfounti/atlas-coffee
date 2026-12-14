package com.atlas.community.feed;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.community.client.MenuClient;
import com.atlas.community.client.Remote;
import com.atlas.community.client.UserClient;
import com.atlas.community.config.CommunityProperties;
import com.atlas.community.config.SentinelRules;
import com.atlas.community.feed.dto.DrinkPick;
import com.atlas.community.feed.dto.NewPostRequest;
import com.atlas.community.feed.entity.Comment;
import com.atlas.community.feed.entity.Post;
import com.atlas.community.feed.entity.PostLike;
import com.atlas.community.feed.entity.PostReport;
import com.atlas.community.feed.entity.SpaceMember;
import com.atlas.community.feed.mapper.CommentMapper;
import com.atlas.community.feed.mapper.PostLikeMapper;
import com.atlas.community.feed.mapper.PostMapper;
import com.atlas.community.feed.mapper.PostReportMapper;
import com.atlas.community.feed.mapper.SpaceMemberMapper;
import com.atlas.community.feed.vo.CommentVO;
import com.atlas.community.feed.vo.DrinkCardVO;
import com.atlas.community.feed.vo.LikeVO;
import com.atlas.community.feed.vo.ModerationItemVO;
import com.atlas.community.feed.vo.PostPageVO;
import com.atlas.community.feed.vo.PostVO;
import com.atlas.community.feed.vo.SpaceVO;
import com.atlas.community.space.Space;
import com.atlas.community.space.SpaceCatalog;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The spaces' feeds. Rules (BR-24 to BR-29):
 * <ul>
 *   <li>customers post and comment only in spaces they joined; frozen accounts cannot; staff post anywhere;</li>
 *   <li>a post or comment is checked by {@link ContentRules}; a drink card by service-menu, like an order line;</li>
 *   <li>a customer may post and comment only so often (Sentinel hot-parameter rules, per customer);</li>
 *   <li>one like and one report per customer and post (unique keys); every count is counted from those rows;</li>
 *   <li>a post reported by enough different customers is hidden until staff decide; hidden posts are seen
 *       only by their author and staff; staff can hide any post and keep (restore) it.</li>
 * </ul>
 * Status changes are conditional updates, like orders: hiding a deleted post or deleting twice changes nothing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommunityService {

    private static final int MAX_PAGE = 50;
    private static final int MAX_COMMENTS = 200;
    private static final int MODERATION_LIMIT = 100;
    private static final Set<String> REASONS = Set.of("SPAM", "RUDE", "OFF_TOPIC", "OTHER");

    private final SpaceCatalog catalog;
    private final ContentRules rules;
    private final CommunityProperties properties;
    private final PostMapper postMapper;
    private final CommentMapper commentMapper;
    private final PostLikeMapper likeMapper;
    private final PostReportMapper reportMapper;
    private final SpaceMemberMapper memberMapper;
    private final UserClient userClient;
    private final MenuClient menuClient;
    private final ObjectMapper json;

    // ---------------------------------------------------------------- spaces

    public List<SpaceVO> spaces(Long userId) {
        List<Space> spaces = catalog.spaces();
        Map<String, Long> members = countBy(memberMapper, "space_key", null);
        Map<String, Long> posts = countBy(postMapper, "space_key", Post.VISIBLE);
        Map<String, LocalDateTime> latest = latestPostBySpace();
        Set<String> joined = joinedSpaces(userId);
        return spaces.stream().map(s -> toVO(s, members.getOrDefault(s.key(), 0L), posts.getOrDefault(s.key(), 0L),
                joined.contains(s.key()), latest.get(s.key()))).toList();
    }

    public SpaceVO space(Long userId, String key) {
        catalog.require(key);
        return spaces(userId).stream().filter(s -> s.key().equals(key)).findFirst().orElseThrow();
    }

    /** Joining twice is the same as joining once (unique key). */
    public SpaceVO join(Long userId, String key) {
        catalog.require(key);
        SpaceMember member = new SpaceMember();
        member.setSpaceKey(key);
        member.setUserId(userId);
        member.setJoinTime(LocalDateTime.now());
        try {
            memberMapper.insert(member);
            log.info("User {} joined space {}", userId, key);
        } catch (DuplicateKeyException alreadyMember) {
            // nothing to do
        }
        return space(userId, key);
    }

    public SpaceVO leave(Long userId, String key) {
        catalog.require(key);
        if (memberMapper.delete(new LambdaQueryWrapper<SpaceMember>()
                .eq(SpaceMember::getSpaceKey, key).eq(SpaceMember::getUserId, userId)) > 0) {
            log.info("User {} left space {}", userId, key);
        }
        return space(userId, key);
    }

    // ---------------------------------------------------------------- feed

    /**
     * Newest first, {@code limit} posts older than {@code before}. Others' hidden posts and posts the
     * customer reported are left out; staff see hidden posts too (marked).
     */
    public PostPageVO feed(Long userId, boolean staff, String key, Long before, Integer limit) {
        catalog.require(key);
        int size = Math.min(Math.max(limit == null ? properties.getPageSize() : limit, 1), MAX_PAGE);
        LambdaQueryWrapper<Post> query = new LambdaQueryWrapper<Post>().eq(Post::getSpaceKey, key);
        if (staff) {
            query.ne(Post::getStatus, Post.DELETED);
        } else {
            query.and(w -> w.eq(Post::getStatus, Post.VISIBLE)
                    .or(o -> o.eq(Post::getStatus, Post.HIDDEN).eq(Post::getAuthorId, userId)));
            // userId is a Long from the gateway header, never text, so it is safe inside the SQL.
            query.notInSql(Post::getId, "SELECT post_id FROM t_post_report WHERE user_id = " + userId);
        }
        if (before != null) {
            query.lt(Post::getId, before);
        }
        query.orderByDesc(Post::getId).last("LIMIT " + (size + 1));
        List<Post> found = postMapper.selectList(query);
        boolean more = found.size() > size;
        List<Post> page = more ? found.subList(0, size) : found;
        return new PostPageVO(toVOs(page, userId, staff), more ? page.get(page.size() - 1).getId() : null);
    }

    public PostVO post(Long userId, boolean staff, Long postId) {
        return toVO(visible(postId, userId, staff), userId, staff);
    }

    /**
     * Publishes a post. Local checks first (space, membership, text), then the per-customer limit, then
     * the remote checks: the account (service-user) and the drink card (service-menu).
     */
    public PostVO publish(Long userId, boolean staff, String key, NewPostRequest request) {
        Space space = catalog.require(key);
        if (!staff) {
            requireMember(userId, key);
        }
        DrinkPick pick = request.drink();
        String body = rules.post(request.text(), pick != null);
        return limited(SentinelRules.POST, userId, () -> {
            UserInfoDTO author = author(userId);
            DrinkCardVO card = pick == null ? null : drinkCard(pick);
            Post post = new Post();
            post.setSpaceKey(key);
            post.setAuthorId(userId);
            post.setAuthorName(author.getUsername());
            post.setStaff(staff);
            post.setBody(body);
            post.setDrink(card == null ? null : write(card));
            post.setStatus(Post.VISIBLE);
            post.setReviewed(false);
            LocalDateTime now = LocalDateTime.now();
            post.setCreateTime(now);
            post.setUpdateTime(now);
            postMapper.insert(post);
            log.info("Post {} in {} by {} {}{}", post.getId(), space.key(), staff ? "staff" : "user", userId,
                    card == null ? "" : " with a drink card for " + card.name().getEn());
            return toVO(post, userId, staff);
        });
    }

    /** Author or staff; deleted posts are gone for everyone. */
    public void delete(Long userId, boolean staff, Long postId) {
        Post post = visible(postId, userId, staff);
        if (!staff && !post.getAuthorId().equals(userId)) {
            throw new BizException(ResultCode.FORBIDDEN, "You can only delete your own posts");
        }
        if (postMapper.update(null, new LambdaUpdateWrapper<Post>()
                .eq(Post::getId, postId)
                .ne(Post::getStatus, Post.DELETED)
                .set(Post::getStatus, Post.DELETED)
                .set(Post::getUpdateTime, LocalDateTime.now())) > 0) {
            log.info("Post {} deleted by {} {}", postId, staff ? "staff" : "its author", userId);
        }
    }

    // ---------------------------------------------------------------- comments

    public List<CommentVO> comments(Long userId, boolean staff, Long postId) {
        visible(postId, userId, staff);
        return commentMapper.selectList(new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getPostId, postId)
                        .eq(Comment::getStatus, Post.VISIBLE)
                        .orderByAsc(Comment::getId)
                        .last("LIMIT " + MAX_COMMENTS))
                .stream().map(c -> toVO(c, userId)).toList();
    }

    public CommentVO comment(Long userId, boolean staff, Long postId, String text) {
        Post post = visible(postId, userId, staff);
        if (!staff) {
            requireMember(userId, post.getSpaceKey());
        }
        String body = rules.comment(text);
        return limited(SentinelRules.COMMENT, userId, () -> {
            UserInfoDTO author = author(userId);
            Comment comment = new Comment();
            comment.setPostId(postId);
            comment.setAuthorId(userId);
            comment.setAuthorName(author.getUsername());
            comment.setStaff(staff);
            comment.setBody(body);
            comment.setStatus(Post.VISIBLE);
            comment.setCreateTime(LocalDateTime.now());
            commentMapper.insert(comment);
            return toVO(comment, userId);
        });
    }

    public void deleteComment(Long userId, boolean staff, Long commentId) {
        Comment comment = commentMapper.selectById(commentId);
        if (comment == null || Post.DELETED.equals(comment.getStatus())) {
            throw new BizException(ResultCode.NOT_FOUND, "Comment not found");
        }
        visible(comment.getPostId(), userId, staff);
        if (!staff && !comment.getAuthorId().equals(userId)) {
            throw new BizException(ResultCode.FORBIDDEN, "You can only delete your own comments");
        }
        commentMapper.update(null, new LambdaUpdateWrapper<Comment>()
                .eq(Comment::getId, commentId)
                .ne(Comment::getStatus, Post.DELETED)
                .set(Comment::getStatus, Post.DELETED));
    }

    // ---------------------------------------------------------------- likes and reports

    /** Liking twice is the same as liking once (unique key); anyone who can see the post may like it. */
    public LikeVO like(Long userId, boolean staff, Long postId) {
        visible(postId, userId, staff);
        PostLike like = new PostLike();
        like.setPostId(postId);
        like.setUserId(userId);
        like.setCreateTime(LocalDateTime.now());
        try {
            likeMapper.insert(like);
        } catch (DuplicateKeyException alreadyLiked) {
            // nothing to do
        }
        return likeState(postId, userId);
    }

    public LikeVO unlike(Long userId, boolean staff, Long postId) {
        visible(postId, userId, staff);
        likeMapper.delete(new LambdaQueryWrapper<PostLike>().eq(PostLike::getPostId, postId).eq(PostLike::getUserId, userId));
        return likeState(postId, userId);
    }

    /**
     * A customer reports someone else's post, once. When enough different customers have reported it and
     * staff have not decided to keep it, it is hidden (one conditional update, so it is hidden once).
     */
    public void report(Long userId, boolean staff, Long postId, String reason) {
        if (staff) {
            throw new BizException(ResultCode.BAD_REQUEST, "Staff can hide a post directly");
        }
        Post post = visible(postId, userId, false);
        if (post.getAuthorId().equals(userId)) {
            throw new BizException(ResultCode.BAD_REQUEST, "You cannot report your own post");
        }
        PostReport report = new PostReport();
        report.setPostId(postId);
        report.setUserId(userId);
        report.setReason(reason != null && REASONS.contains(reason) ? reason : "OTHER");
        report.setCreateTime(LocalDateTime.now());
        try {
            reportMapper.insert(report);
        } catch (DuplicateKeyException alreadyReported) {
            return;
        }
        long reports = reportMapper.selectCount(new LambdaQueryWrapper<PostReport>().eq(PostReport::getPostId, postId));
        log.info("Post {} reported by user {} ({}), {} report(s)", postId, userId, report.getReason(), reports);
        if (reports >= properties.getAutoHideReports()
                && postMapper.update(null, new LambdaUpdateWrapper<Post>()
                .eq(Post::getId, postId)
                .eq(Post::getStatus, Post.VISIBLE)
                .eq(Post::getReviewed, false)
                .set(Post::getStatus, Post.HIDDEN)
                .set(Post::getHiddenReason, Post.BY_REPORTS)
                .set(Post::getUpdateTime, LocalDateTime.now())) > 0) {
            log.info("Post {} hidden after {} reports, waiting for staff", postId, reports);
        }
    }

    // ---------------------------------------------------------------- staff

    public PostVO hide(Long staffId, Long postId, String note) {
        visible(postId, staffId, true);
        String cleanNote = note == null || note.isBlank() ? null : note.strip();
        if (postMapper.update(null, new LambdaUpdateWrapper<Post>()
                .eq(Post::getId, postId)
                .eq(Post::getStatus, Post.VISIBLE)
                .set(Post::getStatus, Post.HIDDEN)
                .set(Post::getHiddenReason, Post.BY_STAFF)
                .set(Post::getHideNote, cleanNote)
                .set(Post::getUpdateTime, LocalDateTime.now())) > 0) {
            log.info("Post {} hidden by staff {}", postId, staffId);
        }
        return toVO(postMapper.selectById(postId), staffId, true);
    }

    /** Staff keep the post: visible again, and reports no longer hide it. */
    public PostVO restore(Long staffId, Long postId) {
        visible(postId, staffId, true);
        if (postMapper.update(null, new LambdaUpdateWrapper<Post>()
                .eq(Post::getId, postId)
                .in(Post::getStatus, Post.VISIBLE, Post.HIDDEN)
                .set(Post::getStatus, Post.VISIBLE)
                .set(Post::getHiddenReason, null)
                .set(Post::getHideNote, null)
                .set(Post::getReviewed, true)
                .set(Post::getUpdateTime, LocalDateTime.now())) > 0) {
            log.info("Post {} kept by staff {}", postId, staffId);
        }
        return toVO(postMapper.selectById(postId), staffId, true);
    }

    /** Hidden posts, and reported posts staff have not looked at yet; most reported first. */
    public List<ModerationItemVO> moderation(Long staffId) {
        List<Post> posts = postMapper.selectList(new LambdaQueryWrapper<Post>()
                .ne(Post::getStatus, Post.DELETED)
                .and(w -> w.eq(Post::getStatus, Post.HIDDEN)
                        .or(o -> o.eq(Post::getReviewed, false).inSql(Post::getId, "SELECT post_id FROM t_post_report")))
                .orderByDesc(Post::getId)
                .last("LIMIT " + MODERATION_LIMIT));
        if (posts.isEmpty()) {
            return List.of();
        }
        Map<String, Space> spaces = catalog.spaces().stream().collect(Collectors.toMap(Space::key, Function.identity()));
        Map<Long, Map<String, Long>> reasons = new HashMap<>();
        for (PostReport r : reportMapper.selectList(new LambdaQueryWrapper<PostReport>()
                .in(PostReport::getPostId, ids(posts)))) {
            reasons.computeIfAbsent(r.getPostId(), k -> new LinkedHashMap<>()).merge(r.getReason(), 1L, Long::sum);
        }
        List<ModerationItemVO> items = new ArrayList<>();
        for (PostVO vo : toVOs(posts, staffId, true)) {
            Space space = spaces.get(vo.spaceKey());
            items.add(new ModerationItemVO(vo, space == null ? null : space.name(),
                    reasons.getOrDefault(vo.id(), Map.of())));
        }
        items.sort((a, b) -> Long.compare(b.post().reports(), a.post().reports()));
        return items;
    }

    // ---------------------------------------------------------------- helpers

    private interface Work<T> {
        T run();
    }

    /** The Sentinel hot-parameter rule for {@code resource}, counted per customer id. */
    private <T> T limited(String resource, Long userId, Work<T> work) {
        Entry entry;
        try {
            entry = SphU.entry(resource, EntryType.IN, 1, userId);
        } catch (BlockException e) {
            log.warn("{} blocked for user {} by Sentinel hot-parameter rule", resource, userId);
            int perMinute = SentinelRules.POST.equals(resource) ? properties.getPostsPerMinute() : properties.getCommentsPerMinute();
            throw new BizException(ResultCode.POSTING_TOO_FAST, "You can " + (SentinelRules.POST.equals(resource) ? "post" : "comment")
                    + " " + (perMinute == 1 ? "once" : perMinute + " times") + " a minute. Please wait a moment");
        }
        try {
            return work.run();
        } finally {
            entry.exit(1, userId);
        }
    }

    private void requireMember(Long userId, String key) {
        if (!memberMapper.exists(new LambdaQueryWrapper<SpaceMember>()
                .eq(SpaceMember::getSpaceKey, key).eq(SpaceMember::getUserId, userId))) {
            throw new BizException(ResultCode.NOT_IN_SPACE);
        }
    }

    /** The author's account from service-user: frozen accounts cannot write; no check, no post. */
    private UserInfoDTO author(Long userId) {
        UserInfoDTO user;
        try {
            user = Remote.call("service-user", () -> userClient.getById(userId));
        } catch (BizException e) {
            if (e.getCode() == ResultCode.SERVICE_UNAVAILABLE.getCode()) {
                throw new BizException(ResultCode.SERVICE_UNAVAILABLE,
                        "Posting is paused for a moment: accounts cannot be checked. Please try again shortly");
            }
            throw e;
        }
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "Account not found");
        }
        if ("FROZEN".equals(user.getStatus())) {
            throw new BizException(ResultCode.USER_FROZEN, "This account is frozen and cannot post or comment");
        }
        return user;
    }

    /** Checked and priced by service-menu exactly like an order line (BR-26). */
    private DrinkCardVO drinkCard(DrinkPick pick) {
        OrderItemRequest line = new OrderItemRequest();
        line.setDrinkId(pick.drinkId());
        line.setQuantity(1);
        line.setOptions(pick.options());
        List<PricedItem> priced;
        try {
            priced = Remote.call("service-menu", () -> menuClient.prices(List.of(line)));
        } catch (BizException e) {
            if (e.getCode() == ResultCode.SERVICE_UNAVAILABLE.getCode()) {
                throw new BizException(ResultCode.SERVICE_UNAVAILABLE,
                        "The menu cannot be checked right now. Post without the drink, or try again in a moment");
            }
            throw e;
        }
        if (priced == null || priced.isEmpty()) {
            throw new BizException(ResultCode.DRINK_NOT_AVAILABLE);
        }
        PricedItem item = priced.get(0);
        return new DrinkCardVO(item.getDrinkId(), item.getName(), item.getOptions(), item.getUnitPrice());
    }

    /** The post if this viewer may see it (others' hidden and all deleted posts look missing). */
    private Post visible(Long postId, Long userId, boolean staff) {
        Post post = postId == null ? null : postMapper.selectById(postId);
        boolean ok = post != null && !Post.DELETED.equals(post.getStatus())
                && (Post.VISIBLE.equals(post.getStatus()) || staff || post.getAuthorId().equals(userId))
                && catalog.spaces().stream().anyMatch(s -> s.key().equals(post.getSpaceKey()));
        if (!ok) {
            throw new BizException(ResultCode.NOT_FOUND, "Post not found");
        }
        return post;
    }

    private LikeVO likeState(Long postId, Long userId) {
        long likes = likeMapper.selectCount(new LambdaQueryWrapper<PostLike>().eq(PostLike::getPostId, postId));
        boolean liked = likeMapper.exists(new LambdaQueryWrapper<PostLike>()
                .eq(PostLike::getPostId, postId).eq(PostLike::getUserId, userId));
        return new LikeVO(postId, liked, likes);
    }

    private PostVO toVO(Post post, Long userId, boolean staff) {
        return toVOs(List.of(post), userId, staff).get(0);
    }

    /** One query per count for the whole page, not per post. */
    private List<PostVO> toVOs(List<Post> posts, Long userId, boolean staff) {
        if (posts.isEmpty()) {
            return List.of();
        }
        List<Long> ids = ids(posts);
        Map<Long, Long> likes = countByPost(likeMapper, ids, null);
        Map<Long, Long> comments = countByPost(commentMapper, ids, Post.VISIBLE);
        Map<Long, Long> reports = staff ? countByPost(reportMapper, ids, null) : Map.of();
        Set<Long> liked = likeMapper.selectList(new LambdaQueryWrapper<PostLike>()
                        .select(PostLike::getPostId)
                        .eq(PostLike::getUserId, userId)
                        .in(PostLike::getPostId, ids))
                .stream().map(PostLike::getPostId).collect(Collectors.toSet());
        return posts.stream().map(p -> {
            boolean mine = p.getAuthorId().equals(userId);
            boolean showState = staff || mine;
            return new PostVO(p.getId(), p.getSpaceKey(), p.getAuthorName(), Boolean.TRUE.equals(p.getStaff()), mine,
                    p.getBody(), read(p.getDrink()), likes.getOrDefault(p.getId(), 0L), liked.contains(p.getId()),
                    comments.getOrDefault(p.getId(), 0L), showState ? p.getStatus() : Post.VISIBLE,
                    showState ? p.getHiddenReason() : null, showState ? p.getHideNote() : null,
                    reports.getOrDefault(p.getId(), 0L), p.getCreateTime());
        }).toList();
    }

    private CommentVO toVO(Comment c, Long userId) {
        return new CommentVO(c.getId(), c.getPostId(), c.getAuthorName(), Boolean.TRUE.equals(c.getStaff()),
                c.getAuthorId().equals(userId), c.getBody(), c.getCreateTime());
    }

    private SpaceVO toVO(Space s, long members, long posts, boolean joined, LocalDateTime lastPost) {
        return new SpaceVO(s.key(), s.name(), s.tagline(), s.description(), s.color(), s.offers(), s.drinks(),
                members, posts, joined, lastPost);
    }

    private Set<String> joinedSpaces(Long userId) {
        return memberMapper.selectList(new LambdaQueryWrapper<SpaceMember>()
                        .select(SpaceMember::getSpaceKey).eq(SpaceMember::getUserId, userId))
                .stream().map(SpaceMember::getSpaceKey).collect(Collectors.toCollection(HashSet::new));
    }

    private Map<String, LocalDateTime> latestPostBySpace() {
        Map<String, LocalDateTime> result = new HashMap<>();
        for (Map<String, Object> row : postMapper.selectMaps(new QueryWrapper<Post>()
                .select("space_key AS k", "MAX(create_time) AS v")
                .eq("status", Post.VISIBLE)
                .groupBy("space_key"))) {
            Object v = value(row, "v");
            if (v instanceof LocalDateTime t) {
                result.put(String.valueOf(value(row, "k")), t);
            } else if (v instanceof java.sql.Timestamp ts) {
                result.put(String.valueOf(value(row, "k")), ts.toLocalDateTime());
            }
        }
        return result;
    }

    /** SELECT column, COUNT(*) ... GROUP BY column, optionally only rows with the given status. */
    private static <T> Map<String, Long> countBy(com.baomidou.mybatisplus.core.mapper.BaseMapper<T> mapper,
                                                 String column, String status) {
        QueryWrapper<T> query = new QueryWrapper<T>().select(column + " AS k", "COUNT(*) AS n");
        if (status != null) {
            query.eq("status", status);
        }
        query.groupBy(column);
        Map<String, Long> result = new HashMap<>();
        for (Map<String, Object> row : mapper.selectMaps(query)) {
            result.put(String.valueOf(value(row, "k")), ((Number) value(row, "n")).longValue());
        }
        return result;
    }

    private static <T> Map<Long, Long> countByPost(com.baomidou.mybatisplus.core.mapper.BaseMapper<T> mapper,
                                                   Collection<Long> postIds, String status) {
        QueryWrapper<T> query = new QueryWrapper<T>().select("post_id AS k", "COUNT(*) AS n").in("post_id", postIds);
        if (status != null) {
            query.eq("status", status);
        }
        query.groupBy("post_id");
        Map<Long, Long> result = new HashMap<>();
        for (Map<String, Object> row : mapper.selectMaps(query)) {
            result.put(((Number) value(row, "k")).longValue(), ((Number) value(row, "n")).longValue());
        }
        return result;
    }

    /** H2 returns column labels in upper case, MySQL as written. */
    private static Object value(Map<String, Object> row, String label) {
        Object v = row.get(label);
        return v != null ? v : row.get(label.toUpperCase());
    }

    private static List<Long> ids(List<Post> posts) {
        return posts.stream().map(Post::getId).toList();
    }

    private String write(DrinkCardVO card) {
        try {
            return json.writeValueAsString(card);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot store the drink card", e);
        }
    }

    private DrinkCardVO read(String card) {
        if (card == null || card.isBlank()) {
            return null;
        }
        try {
            return json.readValue(card, DrinkCardVO.class);
        } catch (JsonProcessingException e) {
            log.warn("Unreadable drink card ignored: {}", e.getMessage());
            return null;
        }
    }
}
