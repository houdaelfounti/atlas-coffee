package com.atlas.assistant.support.vo;

import java.time.LocalDateTime;

public record TicketMessageVO(String author, String authorName, String body, LocalDateTime createTime) {
}
