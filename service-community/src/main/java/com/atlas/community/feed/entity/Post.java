package com.atlas.community.feed.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_post")
public class Post {
    public static final String VISIBLE = "VISIBLE";
    public static final String HIDDEN = "HIDDEN";
    public static final String DELETED = "DELETED";
    public static final String BY_REPORTS = "REPORTS";
    public static final String BY_STAFF = "STAFF";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String spaceKey;
    private Long authorId;
    private String authorName;
    private Boolean staff;
    private String body;
    /** JSON of a DrinkCardVO, or null */
    private String drink;
    private String status;
    private String hiddenReason;
    private String hideNote;
    private Boolean reviewed;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
