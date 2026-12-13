package com.atlas.assistant.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_ticket")
public class Ticket {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String ticketNo;
    private Long userId;
    private String username;
    private String orderNo;
    private String subject;
    /** TicketStatus name */
    private String status;
    private Boolean customerUnread;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
