package com.atlas.community.feed.vo;

import java.util.List;

/** Newest first; {@code nextBefore} is the id to ask for the next (older) page, null at the end. */
public record PostPageVO(List<PostVO> posts, Long nextBefore) {
}
