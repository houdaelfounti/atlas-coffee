package com.atlas.assistant.support.vo;

import java.time.LocalDateTime;
import java.util.List;

public record TicketVO(String ticketNo, Long userId, String username, String orderNo, String subject,
                       String status, boolean customerUnread, LocalDateTime createTime, LocalDateTime updateTime,
                       List<TicketMessageVO> messages) {
}
