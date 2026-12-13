package com.atlas.assistant.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_ticket_message")
public class TicketMessage {

    public static final String CUSTOMER = "CUSTOMER";
    public static final String STAFF = "STAFF";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ticketId;
    private String author;
    private String authorName;
    private String body;
    private LocalDateTime createTime;
}
