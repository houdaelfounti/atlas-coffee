package com.atlas.community.feed.vo;

import java.time.LocalDateTime;

public record CommentVO(Long id, Long postId, String authorName, boolean staff, boolean mine, String body,
                        LocalDateTime createTime) {
}
