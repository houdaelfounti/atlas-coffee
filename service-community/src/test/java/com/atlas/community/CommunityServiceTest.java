package com.atlas.community;

import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.dto.PricedOption;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.community.client.MenuClient;
import com.atlas.community.client.UserClient;
import com.atlas.community.config.CommunityProperties;
import com.atlas.community.feed.CommunityService;
import com.atlas.community.feed.dto.DrinkPick;
import com.atlas.community.feed.dto.NewPostRequest;
import com.atlas.community.feed.vo.CommentVO;
import com.atlas.community.feed.vo.LikeVO;
import com.atlas.community.feed.vo.ModerationItemVO;
import com.atlas.community.feed.vo.PostPageVO;
import com.atlas.community.feed.vo.PostVO;
import com.atlas.community.feed.vo.SpaceVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * The spaces' rules on the embedded H2 with the seed posts, service-user and service-menu mocked: no Nacos,
 * Redis or MySQL needed. Tests that write only post in Study Club and Family; Latte Art and Tea keep the
 * seed so their numbers stay known. Every test uses fresh customer ids, because the Sentinel per-customer
 * limit (3 posts a minute) is real here too.
 */
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.sentinel.enabled=false",
        "atlas.community.posts-per-minute=3",
        "atlas.community.comments-per-minute=6",
        "atlas.community.auto-hide-reports=3",
})
class CommunityServiceTest {

    private static final AtomicLong USERS = new AtomicLong(1000);
    private static final long ALICE = 1L;
    private static final long FROZEN = 3L;
    private static final long BARISTA = 4L;

    @Autowired
    private CommunityService community;
    @Autowired
    private CommunityProperties properties;

    @MockBean
    private UserClient userClient;
    @MockBean
    private MenuClient menuClient;

    @BeforeEach
    void setUp() {
        doAnswer(inv -> {
            long id = inv.getArgument(0);
            String name = id == BARISTA ? "barista" : id == FROZEN ? "charlie" : "user" + id;
            return Result.ok(new UserInfoDTO(id, name, id == BARISTA ? "BARISTA" : "CUSTOMER",
                    id == FROZEN ? "FROZEN" : "ACTIVE", null, null));
        }).when(userClient).getById(anyLong());
        doAnswer(inv -> {
            List<OrderItemRequest> lines = inv.getArgument(0);
            OrderItemRequest line = lines.get(0);
            if (line.getDrinkId() == 3L && "XXL".equals(line.getOptions().get("SIZE"))) {
                return Result.fail(ResultCode.OPTION_INVALID.getCode(), "Americano has no size XXL");
            }
            return Result.ok(List.of(new PricedItem(3L, "COFFEE", new LocalizedText("Americano", "美式"),
                    List.of(new PricedOption("SIZE", "L", new LocalizedText("Large", "大杯"), new BigDecimal("4.00"))),
                    new BigDecimal("26.00"), 1, new BigDecimal("26.00"))));
        }).when(menuClient).prices(any());
    }

    @Test
    void spacesComeFromConfigurationWithTheirNumbers() {
        List<SpaceVO> spaces = community.spaces(ALICE);

        assertThat(spaces).extracting(SpaceVO::key).containsExactly("study", "family", "latte-art", "tea");
        SpaceVO tea = spaces.get(3);
        assertThat(tea.name().getZh()).isEqualTo("茶与抹茶");
        assertThat(tea.drinks()).contains(7L, 40L);
        assertThat(tea.joined()).isTrue();
        assertThat(tea.members()).isEqualTo(1);
        assertThat(tea.posts()).isEqualTo(2);
        assertThat(tea.lastPostTime()).isNotNull();
        SpaceVO latteArt = spaces.get(2);
        assertThat(latteArt.joined()).isFalse();
        assertThat(spaces.get(0).offers()).containsExactly("STUDY");
        assertThat(spaces.get(1).offers()).containsExactly("FAMILY", "LITTLE_ONES");
    }

    @Test
    void aSpaceSwitchedOffInNacosDisappearsAndComesBackWithItsPosts() {
        properties.getSpaces().get("tea").setEnabled(false);
        try {
            assertThat(community.spaces(ALICE)).extracting(SpaceVO::key).doesNotContain("tea");
            assertThatThrownBy(() -> community.feed(ALICE, false, "tea", null, null))
                    .isInstanceOf(BizException.class).extracting("code").isEqualTo(404);
            assertThatThrownBy(() -> community.like(ALICE, false, 8L)).extracting("code").isEqualTo(404);
        } finally {
            properties.getSpaces().get("tea").setEnabled(true);
        }
        assertThat(community.feed(ALICE, false, "tea", null, null).posts()).hasSize(2);
    }

    @Test
    void theFeedIsNewestFirstInPagesWithTheSeededDrinkCards() {
        PostPageVO first = community.feed(ALICE, false, "latte-art", null, 1);
        assertThat(first.posts()).extracting(PostVO::id).containsExactly(6L);
        assertThat(first.nextBefore()).isEqualTo(6L);
        assertThat(first.posts().get(0).likes()).isEqualTo(1);
        assertThat(first.posts().get(0).comments()).isEqualTo(1);
        PostPageVO second = community.feed(ALICE, false, "latte-art", first.nextBefore(), 1);
        assertThat(second.posts()).extracting(PostVO::id).containsExactly(5L);
        assertThat(second.nextBefore()).isNull();
        PostVO tip = second.posts().get(0);
        assertThat(tip.staff()).isTrue();
        assertThat(tip.drink().name().getEn()).isEqualTo("Flat White");
        assertThat(tip.likes()).isZero();
        assertThat(tip.liked()).isFalse();

        PostVO matcha = community.feed(ALICE, false, "tea", null, null).posts().get(0);
        assertThat(matcha.mine()).isTrue();
        assertThat(matcha.body()).startsWith("抹茶拿铁");
        assertThat(matcha.drink().unitPrice()).isEqualByComparingTo("33.00");
        assertThat(matcha.drink().options()).extracting(PricedOption::getCode).containsExactly("COCONUT");
        assertThat(matcha.comments()).isEqualTo(1);
        assertThat(community.comments(ALICE, false, matcha.id())).extracting(CommentVO::authorName).containsExactly("barista");
    }

    @Test
    void customersPostOnlyInSpacesTheyJoinedAndStaffPostAnywhere() {
        long customer = USERS.incrementAndGet();
        assertThatThrownBy(() -> community.publish(customer, false, "study", text("Hello")))
                .extracting("code").isEqualTo(ResultCode.NOT_IN_SPACE.getCode());
        long before = community.space(customer, "study").members();

        community.join(customer, "study");
        SpaceVO joined = community.join(customer, "study");
        assertThat(joined.joined()).isTrue();
        assertThat(joined.members()).isEqualTo(before + 1);

        PostVO post = community.publish(customer, false, "study", text("  Library is full, cafe it is.\n\n\n\nAnyone?  "));
        assertThat(post.authorName()).isEqualTo("user" + customer);
        assertThat(post.mine()).isTrue();
        assertThat(post.staff()).isFalse();
        assertThat(post.body()).isEqualTo("Library is full, cafe it is.\n\nAnyone?");
        assertThat(community.feed(USERS.incrementAndGet(), false, "study", null, null).posts().get(0).id()).isEqualTo(post.id());

        PostVO staffPost = community.publish(BARISTA, true, "family", text("Kids' hot chocolate is back"));
        assertThat(staffPost.staff()).isTrue();
        assertThat(staffPost.authorName()).isEqualTo("barista");

        SpaceVO left = community.leave(customer, "study");
        assertThat(left.joined()).isFalse();
        assertThatThrownBy(() -> community.comment(customer, false, post.id(), "Still me"))
                .extracting("code").isEqualTo(ResultCode.NOT_IN_SPACE.getCode());
    }

    @Test
    void postsAndCommentsAreCheckedBeforeTheyArePublished() {
        long customer = member("study");
        assertThatThrownBy(() -> community.publish(customer, false, "study", text("   ")))
                .extracting("code").isEqualTo(400);
        assertThatThrownBy(() -> community.publish(customer, false, "study", text("a".repeat(501))))
                .extracting("code").isEqualTo(400);
        assertThatThrownBy(() -> community.publish(customer, false, "study", text("Cheap beans at https://example.com")))
                .extracting("code").isEqualTo(ResultCode.CONTENT_REJECTED.getCode());
        assertThatThrownBy(() -> community.publish(customer, false, "study", text("see www.example.cn")))
                .extracting("code").isEqualTo(ResultCode.CONTENT_REJECTED.getCode());
        // 500 characters is fine, also in Chinese
        PostVO longest = community.publish(customer, false, "study", text("咖".repeat(500)));
        assertThat(longest.body()).hasSize(500);
        assertThatThrownBy(() -> community.comment(customer, false, longest.id(), "x".repeat(301)))
                .extracting("code").isEqualTo(400);
        assertThatThrownBy(() -> community.comment(customer, false, longest.id(), "buy at shop.xyz now"))
                .extracting("code").isEqualTo(ResultCode.CONTENT_REJECTED.getCode());
        // nothing above reached service-user except the one post that was published
        verify(userClient, org.mockito.Mockito.times(1)).getById(customer);
    }

    @Test
    void aDrinkCardIsCheckedAndPricedByTheMenu() {
        long customer = member("study");
        PostVO post = community.publish(customer, false, "study",
                new NewPostRequest("", new DrinkPick(3L, Map.of("SIZE", "L"))));
        assertThat(post.body()).isEmpty();
        assertThat(post.drink().drinkId()).isEqualTo(3L);
        assertThat(post.drink().name().getZh()).isEqualTo("美式");
        assertThat(post.drink().unitPrice()).isEqualByComparingTo("26.00");
        assertThat(community.post(customer, false, post.id()).drink().options())
                .extracting(PricedOption::getCode).containsExactly("L");

        long other = member("study");
        assertThatThrownBy(() -> community.publish(other, false, "study",
                new NewPostRequest("Huge one", new DrinkPick(3L, Map.of("SIZE", "XXL")))))
                .extracting("code").isEqualTo(ResultCode.OPTION_INVALID.getCode());

        doAnswer(inv -> Result.fail(503, "service-menu is unavailable")).when(menuClient).prices(any());
        long third = member("study");
        assertThatThrownBy(() -> community.publish(third, false, "study",
                new NewPostRequest("Look", new DrinkPick(3L, Map.of()))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("Post without the drink");
        assertThat(community.publish(third, false, "study", text("Fine, words only")).drink()).isNull();
    }

    @Test
    void frozenAccountsCannotWriteAndNothingIsPostedWhileAccountsCannotBeChecked() {
        community.join(FROZEN, "study");
        assertThatThrownBy(() -> community.publish(FROZEN, false, "study", text("Hi")))
                .extracting("code").isEqualTo(ResultCode.USER_FROZEN.getCode());
        assertThatThrownBy(() -> community.comment(FROZEN, false, 2L, "Hi"))
                .extracting("code").isEqualTo(ResultCode.USER_FROZEN.getCode());

        long customer = member("study");
        doAnswer(inv -> Result.fail(503, "service-user is unavailable")).when(userClient).getById(anyLong());
        long posts = community.space(customer, "study").posts();
        assertThatThrownBy(() -> community.publish(customer, false, "study", text("Anyone here?")))
                .extracting("code").isEqualTo(503);
        assertThat(community.space(customer, "study").posts()).isEqualTo(posts);
        verify(menuClient, never()).prices(any());
    }

    @Test
    void eachCustomerMayPostOnlySoOftenOthersAreNotSlowedDown() {
        long busy = member("study");
        for (int i = 1; i <= 3; i++) {
            community.publish(busy, false, "study", text("Post " + i));
        }
        assertThatThrownBy(() -> community.publish(busy, false, "study", text("Post 4")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("3 times a minute")
                .extracting("code").isEqualTo(ResultCode.POSTING_TOO_FAST.getCode());

        long other = member("study");
        assertThat(community.publish(other, false, "study", text("Not slowed down")).id()).isNotNull();
    }

    @Test
    void aLikeCountsOncePerCustomerEvenWhenSentInParallel() throws Exception {
        long author = member("family");
        long post = community.publish(author, false, "family", text("Rainy day hot chocolates")).id();
        long fan = USERS.incrementAndGet();

        List<LikeVO> same = parallel(10, i -> community.like(fan, false, post));
        assertThat(same).allSatisfy(l -> assertThat(l.liked()).isTrue());
        assertThat(community.post(fan, false, post).likes()).isEqualTo(1);

        List<Long> others = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            others.add(USERS.incrementAndGet());
        }
        parallel(8, i -> community.like(others.get(i), false, post));
        assertThat(community.post(fan, false, post).likes()).isEqualTo(9);
        assertThat(community.post(fan, false, post).liked()).isTrue();
        assertThat(community.post(author, false, post).liked()).isFalse();

        LikeVO unliked = community.unlike(fan, false, post);
        assertThat(unliked.liked()).isFalse();
        assertThat(unliked.likes()).isEqualTo(8);
        assertThat(community.unlike(fan, false, post).likes()).isEqualTo(8);
    }

    @Test
    void threeReportsHideAPostUntilStaffDecideAndKeptPostsStayVisible() {
        long author = member("family");
        long post = community.publish(author, false, "family", text("Totally normal post")).id();
        assertThatThrownBy(() -> community.report(author, false, post, "SPAM"))
                .extracting("code").isEqualTo(400);
        assertThatThrownBy(() -> community.report(BARISTA, true, post, "SPAM"))
                .extracting("code").isEqualTo(400);

        long r1 = USERS.incrementAndGet();
        long r2 = USERS.incrementAndGet();
        long r3 = USERS.incrementAndGet();
        long bystander = USERS.incrementAndGet();
        community.report(r1, false, post, "SPAM");
        community.report(r1, false, post, "RUDE");
        // the reporter no longer sees it; others still do
        assertThat(feedIds(r1)).doesNotContain(post);
        assertThat(feedIds(bystander)).contains(post);
        community.report(r2, false, post, "SPAM");
        assertThat(community.post(bystander, false, post).status()).isEqualTo("VISIBLE");
        community.report(r3, false, post, "weird reason");

        assertThat(feedIds(bystander)).doesNotContain(post);
        assertThatThrownBy(() -> community.post(bystander, false, post)).extracting("code").isEqualTo(404);
        PostVO authorView = community.post(author, false, post);
        assertThat(authorView.status()).isEqualTo("HIDDEN");
        assertThat(authorView.hiddenReason()).isEqualTo("REPORTS");
        assertThat(authorView.reports()).isZero();
        PostVO staffView = community.post(BARISTA, true, post);
        assertThat(staffView.reports()).isEqualTo(3);

        ModerationItemVO item = community.moderation(BARISTA).stream()
                .filter(m -> m.post().id() == post).findFirst().orElseThrow();
        assertThat(item.reasons()).containsEntry("SPAM", 2L).containsEntry("OTHER", 1L);
        assertThat(item.spaceName().getEn()).isEqualTo("Family & Little Ones");

        PostVO kept = community.restore(BARISTA, post);
        assertThat(kept.status()).isEqualTo("VISIBLE");
        community.report(USERS.incrementAndGet(), false, post, "SPAM");
        assertThat(community.post(bystander, false, post).status()).isEqualTo("VISIBLE");
        assertThat(community.moderation(BARISTA)).noneMatch(m -> m.post().id() == post);
    }

    @Test
    void staffHideWithANoteAndAuthorsDeleteTheirOwnPosts() {
        long author = member("family");
        long other = member("family");
        long post = community.publish(author, false, "family", text("Selling my pram, message me")).id();

        PostVO hidden = community.hide(BARISTA, post, "Please no selling in the spaces");
        assertThat(hidden.status()).isEqualTo("HIDDEN");
        assertThat(community.post(author, false, post).hideNote()).isEqualTo("Please no selling in the spaces");
        assertThatThrownBy(() -> community.comments(other, false, post)).extracting("code").isEqualTo(404);
        assertThatThrownBy(() -> community.like(other, false, post)).extracting("code").isEqualTo(404);

        assertThatThrownBy(() -> community.delete(other, false, post)).extracting("code").isEqualTo(404);
        long visible = community.publish(other, false, "family", text("Thanks for the tips!")).id();
        assertThatThrownBy(() -> community.delete(author, false, visible)).extracting("code").isEqualTo(403);

        community.delete(author, false, post);
        assertThatThrownBy(() -> community.post(BARISTA, true, post)).extracting("code").isEqualTo(404);
        assertThatThrownBy(() -> community.restore(BARISTA, post)).extracting("code").isEqualTo(404);
    }

    @Test
    void commentsAreCountedAndAuthorsCanDeleteThem() {
        long author = member("family");
        long friend = member("family");
        long post = community.publish(author, false, "family", text("Best kids' drink?")).id();

        CommentVO mine = community.comment(friend, false, post, "Steamer with vanilla!");
        community.comment(author, false, post, "Thanks");
        assertThat(community.post(author, false, post).comments()).isEqualTo(2);
        assertThat(community.comments(author, false, post)).extracting(CommentVO::mine).containsExactly(false, true);

        assertThatThrownBy(() -> community.deleteComment(author, false, mine.id())).extracting("code").isEqualTo(403);
        community.deleteComment(friend, false, mine.id());
        assertThat(community.post(author, false, post).comments()).isEqualTo(1);
        assertThatThrownBy(() -> community.comment(USERS.incrementAndGet(), false, post, "Me too"))
                .extracting("code").isEqualTo(ResultCode.NOT_IN_SPACE.getCode());
    }

    // ---------------------------------------------------------------- helpers

    private long member(String space) {
        long id = USERS.incrementAndGet();
        community.join(id, space);
        return id;
    }

    private List<Long> feedIds(long viewer) {
        return community.feed(viewer, false, "family", null, 50).posts().stream().map(PostVO::id).toList();
    }

    private static NewPostRequest text(String text) {
        return new NewPostRequest(text, null);
    }

    private interface Indexed<T> {
        T call(int i) throws Exception;
    }

    private static <T> List<T> parallel(int n, Indexed<T> work) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int index = i;
                Callable<T> task = () -> {
                    start.await();
                    return work.call(index);
                };
                futures.add(pool.submit(task));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
