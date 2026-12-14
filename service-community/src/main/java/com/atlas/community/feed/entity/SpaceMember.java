package com.atlas.community.feed.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** A customer who joined a space: unique (space_key, user_id). */
@Data
@TableName("t_space_member")
public class SpaceMember {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String spaceKey;
    private Long userId;
    private LocalDateTime joinTime;
}
