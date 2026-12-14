package com.atlas.community.feed;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.community.config.CommunityProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * What a post or comment may contain (BR-25): not empty, not too long, no links. Links are the usual spam
 * and phishing vector; a drink is shared as a drink card instead. The text is stored as typed and shown
 * escaped by the front end, so markup is harmless.
 */
@Component
@RequiredArgsConstructor
public class ContentRules {

    private static final Pattern LINK = Pattern.compile(
            "(?i)(https?://|www\\.|\\b[a-z0-9-]{2,}\\.(com|cn|net|org|io|top|xyz|link|ly|co|me|cc|info|site|shop)\\b)");
    private static final Pattern MANY_BLANK_LINES = Pattern.compile("\\n{3,}");

    private final CommunityProperties properties;

    /** @return the cleaned text (trimmed, at most one empty line in a row), possibly empty if a drink is shared */
    public String post(String text, boolean withDrink) {
        String clean = clean(text);
        if (clean.isEmpty() && !withDrink) {
            throw new BizException(ResultCode.BAD_REQUEST, "Write something or share a drink");
        }
        check(clean, properties.getMaxPostLength(), "Posts");
        return clean;
    }

    public String comment(String text) {
        String clean = clean(text);
        if (clean.isEmpty()) {
            throw new BizException(ResultCode.BAD_REQUEST, "Write something first");
        }
        check(clean, properties.getMaxCommentLength(), "Comments");
        return clean;
    }

    private void check(String text, int max, String what) {
        if (text.codePointCount(0, text.length()) > max) {
            throw new BizException(ResultCode.BAD_REQUEST, what + " can be at most " + max + " characters");
        }
        if (properties.isBlockLinks() && LINK.matcher(text).find()) {
            throw new BizException(ResultCode.CONTENT_REJECTED,
                    "Links are not allowed in the spaces. Share a drink card instead");
        }
    }

    private static String clean(String text) {
        if (text == null) {
            return "";
        }
        return MANY_BLANK_LINES.matcher(text.replace("\r\n", "\n").strip()).replaceAll("\n\n");
    }
}
