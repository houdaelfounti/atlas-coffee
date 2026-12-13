package com.atlas.assistant.support;

import com.atlas.assistant.client.MenuClient;
import com.atlas.assistant.client.OrderClient;
import com.atlas.assistant.client.UserClient;
import com.atlas.assistant.support.dto.NewTicketRequest;
import com.atlas.assistant.support.vo.TicketVO;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static com.atlas.assistant.Fixtures.LATTE;
import static com.atlas.assistant.Fixtures.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Support requests on the embedded H2, with the other services mocked: no Nacos, Redis or MySQL needed. */
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.sentinel.enabled=false",
        "atlas.assistant.max-open-tickets=3",
})
class TicketServiceTest {

    private static final AtomicLong USERS = new AtomicLong(100);
    private static final long STAFF = 4L;

    @Autowired
    private TicketService tickets;

    @MockBean
    private OrderClient orderClient;
    @MockBean
    private UserClient userClient;
    @MockBean
    private MenuClient menuClient;

    private long customer;

    @BeforeEach
    void setUp() {
        customer = USERS.incrementAndGet();
        when(userClient.getById(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return Result.ok(new UserInfoDTO(id, id == STAFF ? "barista" : "alice" + id, null, null, null, null));
        });
        when(orderClient.history(eq(customer), anyInt()))
                .thenReturn(Result.ok(List.of(order("2129800000000482706", "PICKED_UP", LATTE, 1, Map.of()))));
    }

    @Test
    void aConversationBetweenCustomerAndStaff() {
        TicketVO opened = tickets.open(customer, new NewTicketRequest(null, "My latte was cold", "#482706"));

        assertThat(opened.status()).isEqualTo("OPEN");
        assertThat(opened.orderNo()).isEqualTo("2129800000000482706");
        assertThat(opened.subject()).isEqualTo("My latte was cold");
        assertThat(opened.username()).isEqualTo("alice" + customer);
        assertThat(tickets.inbox("OPEN")).extracting(TicketVO::ticketNo).contains(opened.ticketNo());

        TicketVO answered = tickets.staffReply(STAFF, opened.ticketNo(), "Sorry! Your next one is on us.");
        assertThat(answered.status()).isEqualTo("ANSWERED");
        assertThat(answered.customerUnread()).isTrue();
        assertThat(answered.messages()).extracting(m -> m.author() + ":" + m.authorName())
                .containsExactly("CUSTOMER:alice" + customer, "STAFF:barista");

        tickets.markRead(customer, opened.ticketNo());
        TicketVO again = tickets.customerReply(customer, opened.ticketNo(), "Thanks!");
        assertThat(again.status()).isEqualTo("OPEN");
        assertThat(again.customerUnread()).isFalse();

        TicketVO closed = tickets.close(customer, false, opened.ticketNo());
        assertThat(closed.status()).isEqualTo("CLOSED");
        assertThatThrownBy(() -> tickets.staffReply(STAFF, opened.ticketNo(), "Anything else?"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.TICKET_CLOSED.getCode());
        assertThatThrownBy(() -> tickets.close(STAFF, true, opened.ticketNo()))
                .extracting("code").isEqualTo(ResultCode.TICKET_CLOSED.getCode());
    }

    @Test
    void onlyOwnOrdersCanBeReferenced() {
        assertThatThrownBy(() -> tickets.open(customer, new NewTicketRequest("Hi", "About this order", "999999")))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.NOT_FOUND.getCode());
    }

    @Test
    void atMostThreeOpenRequestsPerCustomer() {
        for (int i = 0; i < 3; i++) {
            tickets.open(customer, new NewTicketRequest("Question " + i, "Hello", null));
        }
        assertThatThrownBy(() -> tickets.open(customer, new NewTicketRequest("One more", "Hello", null)))
                .extracting("code").isEqualTo(ResultCode.TICKET_LIMIT.getCode());

        // Closing one frees a place.
        String first = tickets.mine(customer).get(2).ticketNo();
        tickets.close(customer, false, first);
        assertThat(tickets.open(customer, new NewTicketRequest("One more", "Hello", null)).status()).isEqualTo("OPEN");
    }

    @Test
    void customersCannotSeeOrTouchOtherCustomersRequests() {
        TicketVO mine = tickets.open(customer, new NewTicketRequest(null, "Private question", null));
        long stranger = USERS.incrementAndGet();

        assertThat(tickets.mine(stranger)).isEmpty();
        assertThatThrownBy(() -> tickets.customerReply(stranger, mine.ticketNo(), "Hi"))
                .extracting("code").isEqualTo(ResultCode.NOT_FOUND.getCode());
        assertThatThrownBy(() -> tickets.close(stranger, false, mine.ticketNo()))
                .extracting("code").isEqualTo(ResultCode.NOT_FOUND.getCode());
    }

    @Test
    void namesFallBackWhenTheUserServiceIsDown() {
        when(userClient.getById(anyLong())).thenReturn(Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), "down"));

        TicketVO opened = tickets.open(customer, new NewTicketRequest(null, "Hello", null));

        assertThat(opened.username()).isEqualTo("Customer #" + customer);
    }
}
