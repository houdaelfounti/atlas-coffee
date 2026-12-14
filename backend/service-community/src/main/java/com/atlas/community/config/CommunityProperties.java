package com.atlas.community.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * atlas.community.* from application.yml, overridden live by Nacos Config (service-community.yaml).
 * Spaces are a map, so Nacos can change one field of one space (e.g. switch a space off) without
 * repeating the rest.
 */
@Data
@ConfigurationProperties(prefix = "atlas.community")
public class CommunityProperties {

    /** Sentinel hot-parameter rule "communityPost": posts one customer may publish per minute. */
    private int postsPerMinute = 3;
    /** Sentinel hot-parameter rule "communityComment": comments one customer may write per minute. */
    private int commentsPerMinute = 6;
    /** A post reported by this many different customers is hidden until staff look at it. */
    private int autoHideReports = 3;
    private int maxPostLength = 500;
    private int maxCommentLength = 300;
    private int pageSize = 20;
    /** Links are refused in posts and comments (spam, phishing); customers share drinks as drink cards. */
    private boolean blockLinks = true;

    private Map<String, Space> spaces = new LinkedHashMap<>();

    @Data
    public static class Space {
        private boolean enabled = true;
        private int sort = 100;
        private String nameEn;
        private String nameZh;
        private String taglineEn;
        private String taglineZh;
        private String descriptionEn;
        private String descriptionZh;
        /** Accent colour of the space's pages, e.g. "#3f6fa8". */
        private String color = "#6f4428";
        /** Codes of service-promo offers that fit the space (shown as its combo), e.g. [STUDY]. */
        private List<String> offers = new ArrayList<>();
        /** Menu item ids suggested in the space. */
        private List<Long> drinks = new ArrayList<>();
    }
}
