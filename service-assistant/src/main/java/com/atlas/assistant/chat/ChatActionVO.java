package com.atlas.assistant.chat;

/**
 * Something the chat offers the customer to do. Today only SUPPORT: show the "contact staff" form,
 * pre-filled. Nothing is sent until the customer presses Send.
 */
public record ChatActionVO(String type, String orderNo, String subject, String draft) {

    public static final String SUPPORT = "SUPPORT";
}
