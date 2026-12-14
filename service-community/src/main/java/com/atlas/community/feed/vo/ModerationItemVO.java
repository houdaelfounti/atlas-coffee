package com.atlas.community.feed.vo;

import com.atlas.common.dto.LocalizedText;

import java.util.Map;

/** For staff: a reported or hidden post, its space, and how many reports per reason. */
public record ModerationItemVO(PostVO post, LocalizedText spaceName, Map<String, Long> reasons) {
}
