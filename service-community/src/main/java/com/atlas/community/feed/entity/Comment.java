package com.atlas.community.feed.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_comment")
public class Comment {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long postId;
    private Long authorId;
    private String authorName;
    private Boolean staff;
    private String body;
    /** Post.VISIBLE or Post.DELETED */
    private String status;
    private LocalDateTime createTime;
}
