package com.atlas.assistant.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** atlas.assistant.*: refreshable from Nacos Config, except the API key (environment only). */
@Data
@ConfigurationProperties(prefix = "atlas.assistant")
public class AssistantProperties {

    private Llm llm = new Llm();
    private double chatQps = 5;
    private Breaker breaker = new Breaker();
    private int maxOpenTickets = 3;
    private int historyOrders = 20;

    @Data
    public static class Llm {
        private boolean enabled = true;
        /** Shown in the chat ("AI · Qwen"). */
        private String provider = "Qwen";
        /** OpenAI-compatible endpoint; /chat/completions is appended. */
        private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
        private String model = "qwen-plus";
        private String apiKey = "";
        private int timeoutSeconds = 20;
        private int maxToolRounds = 4;
        private double temperature = 0.3;

        /** The model is used only when switched on and a key is present. */
        public boolean isUsable() {
            return enabled && apiKey != null && !apiKey.isBlank();
        }
    }

    @Data
    public static class Breaker {
        private double errorRatio = 0.5;
        private int minRequests = 3;
        private int statWindowSeconds = 10;
        private int openSeconds = 30;
    }
}
