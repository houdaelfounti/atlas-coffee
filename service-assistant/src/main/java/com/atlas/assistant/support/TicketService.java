package com.atlas.assistant.support;

import com.atlas.assistant.client.OrderClient;
import com.atlas.assistant.client.Remote;
import com.atlas.assistant.client.UserClient;
import com.atlas.assistant.config.AssistantProperties;
import com.atlas.assistant.support.dto.NewTicketRequest;
import com.atlas.assistant.support.entity.Ticket;
import com.atlas.assistant.support.entity.TicketMessage;
import com.atlas.assistant.support.mapper.TicketMapper;
import com.atlas.assistant.support.mapper.TicketMessageMapper;
import com.atlas.assistant.support.vo.TicketMessageVO;
import com.atlas.assistant.support.vo.TicketVO;
import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.atlas.assistant.support.TicketStatus.*;

/**
 * Support requests between customers and staff. Like orders, every status change is one conditional
 * UPDATE ("... WHERE status <> 'CLOSED'"): a reply racing a close can never land on a closed request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TicketService {

    private static final int ORDERS_TO_CHECK = 50;
    private static final int INBOX_LIMIT = 100;

    private final TicketMapper ticketMapper;
    private final TicketMessageMapper messageMapper;
    private final OrderClient orderClient;
    private final UserClient userClient;
    private final AssistantProperties properties;

    // ---------------------------------------------------------------- customer

    /**
     * Opens a request. A customer may have at most atlas.assistant.max-open-tickets that are not closed
     * (checked before the insert, so two requests sent in the same instant could pass it together).
     * An order it refers to must be the customer's own: checked against service-order.
     */
    @Transactional
    public TicketVO open(Long userId, NewTicketRequest request) {
        long notClosed = ticketMapper.selectCount(new LambdaQueryWrapper<Ticket>()
                .eq(Ticket::getUserId, userId)
                .ne(Ticket::getStatus, CLOSED.name()));
        int max = properties.getMaxOpenTickets();
        if (notClosed >= max) {
            throw new BizException(ResultCode.TICKET_LIMIT,
                    "You already have " + max + " open support requests; close one or wait for an answer");
        }
        String orderNo = blankToNull(request.orderNo()) == null ? null : ownOrder(userId, request.orderNo());
        String message = request.message().trim();
        String subject = blankToNull(request.subject()) != null ? request.subject().trim()
                : (message.length() > 60 ? message.substring(0, 57) + "..." : message);

        LocalDateTime now = LocalDateTime.now();
        Ticket ticket = new Ticket();
        ticket.setTicketNo(IdWorker.getIdStr());
        ticket.setUserId(userId);
        ticket.setUsername(nameOf(userId, "Customer #" + userId));
        ticket.setOrderNo(orderNo);
        ticket.setSubject(subject);
        ticket.setStatus(OPEN.name());
        ticket.setCustomerUnread(false);
        ticket.setCreateTime(now);
        ticket.setUpdateTime(now);
        ticketMapper.insert(ticket);
        addMessage(ticket.getId(), TicketMessage.CUSTOMER, ticket.getUsername(), message, now);
        log.info("Support request {} OPEN for user {}{}: {}", ticket.getTicketNo(), userId,
                orderNo == null ? "" : " about order " + orderNo, subject);
        return toVO(ticket);
    }

    public List<TicketVO> mine(Long userId) {
        return toVOs(ticketMapper.selectList(new LambdaQueryWrapper<Ticket>()
                .eq(Ticket::getUserId, userId)
                .orderByDesc(Ticket::getUpdateTime)
                .orderByDesc(Ticket::getId)));
    }

    /** The customer wrote again: back to OPEN, so it shows up for staff. */
    @Transactional
    public TicketVO customerReply(Long userId, String ticketNo, String message) {
        Ticket ticket = owned(userId, ticketNo);
        LocalDateTime now = LocalDateTime.now();
        int updated = ticketMapper.update(null, new LambdaUpdateWrapper<Ticket>()
                .eq(Ticket::getTicketNo, ticketNo)
                .ne(Ticket::getStatus, CLOSED.name())
                .set(Ticket::getStatus, OPEN.name())
                .set(Ticket::getUpdateTime, now));
        if (updated == 0) {
            throw new BizException(ResultCode.TICKET_CLOSED);
        }
        addMessage(ticket.getId(), TicketMessage.CUSTOMER, ticket.getUsername(), message.trim(), now);
        return toVO(find(ticketNo));
    }

    /** The customer has seen the staff reply. */
    public void markRead(Long userId, String ticketNo) {
        owned(userId, ticketNo);
        ticketMapper.update(null, new LambdaUpdateWrapper<Ticket>()
                .eq(Ticket::getTicketNo, ticketNo)
                .set(Ticket::getCustomerUnread, false));
    }

    // ---------------------------------------------------------------- staff

    /** @param filter ACTIVE (default: not closed), OPEN (waiting for staff) or ALL */
    public List<TicketVO> inbox(String filter) {
        LambdaQueryWrapper<Ticket> query = new LambdaQueryWrapper<>();
        if ("OPEN".equals(filter)) {
            query.eq(Ticket::getStatus, OPEN.name());
        } else if (!"ALL".equals(filter)) {
            query.ne(Ticket::getStatus, CLOSED.name());
        }
        // Waiting for staff first, then waiting for the customer, then closed; newest activity first.
        query.last("ORDER BY CASE status WHEN 'OPEN' THEN 0 WHEN 'ANSWERED' THEN 1 ELSE 2 END, update_time DESC"
                + " LIMIT " + INBOX_LIMIT);
        return toVOs(ticketMapper.selectList(query));
    }

    public long openCount() {
        return ticketMapper.selectCount(new LambdaQueryWrapper<Ticket>().eq(Ticket::getStatus, OPEN.name()));
    }

    @Transactional
    public TicketVO staffReply(Long staffId, String ticketNo, String message) {
        Ticket ticket = existing(ticketNo);
        LocalDateTime now = LocalDateTime.now();
        int updated = ticketMapper.update(null, new LambdaUpdateWrapper<Ticket>()
                .eq(Ticket::getTicketNo, ticketNo)
                .ne(Ticket::getStatus, CLOSED.name())
                .set(Ticket::getStatus, ANSWERED.name())
                .set(Ticket::getCustomerUnread, true)
                .set(Ticket::getUpdateTime, now));
        if (updated == 0) {
            throw new BizException(ResultCode.TICKET_CLOSED);
        }
        addMessage(ticket.getId(), TicketMessage.STAFF, nameOf(staffId, "Staff"), message.trim(), now);
        log.info("Support request {} answered by staff {}", ticketNo, staffId);
        return toVO(find(ticketNo));
    }

    // ---------------------------------------------------------------- both

    /** The customer (own requests) or staff (any) closes a request; closing twice is refused. */
    public TicketVO close(Long userId, boolean staff, String ticketNo) {
        if (staff) {
            existing(ticketNo);
        } else {
            owned(userId, ticketNo);
        }
        int updated = ticketMapper.update(null, new LambdaUpdateWrapper<Ticket>()
                .eq(Ticket::getTicketNo, ticketNo)
                .ne(Ticket::getStatus, CLOSED.name())
                .set(Ticket::getStatus, CLOSED.name())
                .set(Ticket::getCustomerUnread, false)
                .set(Ticket::getUpdateTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ResultCode.TICKET_CLOSED);
        }
        log.info("Support request {} CLOSED by {}", ticketNo, staff ? "staff " + userId : "the customer");
        return toVO(find(ticketNo));
    }

    // ---------------------------------------------------------------- helpers

    /** Matches a full order number or its last digits ("#482706") against the customer's own orders. */
    private String ownOrder(Long userId, String reference) {
        String ref = reference.replace("#", "").trim();
        List<OrderHistoryDTO> orders = Remote.call("service-order", () -> orderClient.history(userId, ORDERS_TO_CHECK));
        return orders.stream()
                .map(OrderHistoryDTO::getOrderNo)
                .filter(no -> no.equals(ref) || (ref.length() >= 4 && no.endsWith(ref)))
                .findFirst()
                .orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "Order not found"));
    }

    private String nameOf(Long userId, String fallback) {
        try {
            UserInfoDTO user = Remote.call("service-user", () -> userClient.getById(userId));
            return user == null ? fallback : user.getUsername();
        } catch (BizException e) {
            return fallback;
        }
    }

    private void addMessage(Long ticketId, String author, String authorName, String body, LocalDateTime when) {
        TicketMessage m = new TicketMessage();
        m.setTicketId(ticketId);
        m.setAuthor(author);
        m.setAuthorName(authorName);
        m.setBody(body);
        m.setCreateTime(when);
        messageMapper.insert(m);
    }

    /** Someone else's request looks like a missing one. */
    private Ticket owned(Long userId, String ticketNo) {
        Ticket ticket = find(ticketNo);
        if (ticket == null || !ticket.getUserId().equals(userId)) {
            throw new BizException(ResultCode.NOT_FOUND, "Support request not found");
        }
        return ticket;
    }

    private Ticket existing(String ticketNo) {
        Ticket ticket = find(ticketNo);
        if (ticket == null) {
            throw new BizException(ResultCode.NOT_FOUND, "Support request not found");
        }
        return ticket;
    }

    private Ticket find(String ticketNo) {
        return ticketMapper.selectOne(new LambdaQueryWrapper<Ticket>().eq(Ticket::getTicketNo, ticketNo));
    }

    private List<TicketMessageVO> messageOf(Long ticketId) {
        return messageMapper.selectList(new LambdaQueryWrapper<TicketMessage>()
                        .eq(TicketMessage::getTicketId, ticketId)
                        .orderByAsc(TicketMessage::getId))
                .stream().map(TicketService::toVO).toList();
    }

    private TicketVO toVO(Ticket t) {
        return toVO(t, messageOf(t.getId()));
    }

    /** Lists: one query for all messages. */
    private List<TicketVO> toVOs(List<Ticket> tickets) {
        if (tickets.isEmpty()) {
            return List.of();
        }
        Map<Long, List<TicketMessageVO>> byTicket = messageMapper.selectList(new LambdaQueryWrapper<TicketMessage>()
                        .in(TicketMessage::getTicketId, tickets.stream().map(Ticket::getId).toList())
                        .orderByAsc(TicketMessage::getId))
                .stream()
                .collect(Collectors.groupingBy(TicketMessage::getTicketId,
                        Collectors.mapping(TicketService::toVO, Collectors.toList())));
        return tickets.stream().map(t -> toVO(t, byTicket.getOrDefault(t.getId(), List.of()))).toList();
    }

    private static TicketVO toVO(Ticket t, List<TicketMessageVO> messages) {
        return new TicketVO(t.getTicketNo(), t.getUserId(), t.getUsername(), t.getOrderNo(), t.getSubject(),
                t.getStatus(), Boolean.TRUE.equals(t.getCustomerUnread()), t.getCreateTime(), t.getUpdateTime(),
                messages);
    }

    private static TicketMessageVO toVO(TicketMessage m) {
        return new TicketMessageVO(m.getAuthor(), m.getAuthorName(), m.getBody(), m.getCreateTime());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
