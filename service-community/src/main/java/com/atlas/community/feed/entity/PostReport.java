package com.atlas.community.feed.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** One customer reports one post once: unique (post_id, user_id). */
@Data
@TableName("t_post_report")
public class PostReport {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long postId;
    private Long userId;
    private String reason;
    private LocalDateTime createTime;
}
