package com.atlas.common.result;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ResultCode {

    // General codes
    SUCCESS(200, "success"),
    BAD_REQUEST(400, "Bad request"),
    UNAUTHORIZED(401, "Please log in first"),
    FORBIDDEN(403, "No permission"),
    NOT_FOUND(404, "Not found"),
    TOO_MANY_REQUESTS(429, "The store is busy, please try again in a moment"),
    SERVER_ERROR(500, "Server error"),
    SERVICE_UNAVAILABLE(503, "Service temporarily unavailable, please try again later"),

    // Business codes (match the business rules in the SRS)
    USER_FROZEN(1001, "This account is frozen"),
    STORE_CLOSED(1002, "The store is closed"),
    DRINK_NOT_AVAILABLE(1003, "This drink is not available"),
    OUT_OF_STOCK(1004, "This drink is sold out"),
    QUANTITY_LIMIT_EXCEEDED(1005, "Quantity limit exceeded"),
    COUPON_INVALID(1006, "This coupon cannot be used for this order"),
    INSUFFICIENT_BALANCE(1007, "Insufficient balance"),
    ORDER_STATUS_INVALID(1008, "This action is not allowed in the current order status"),
    PICKUP_CODE_WRONG(1009, "Wrong pickup code"),
    OPTION_INVALID(1010, "This option is not available for this drink"),
    ORDER_ALREADY_STARTED(1011, "The barista has already started this order, so it can no longer be refunded"),
    ORDER_REFUNDED(1012, "The customer cancelled this order and was refunded"),
    TICKET_LIMIT(1013, "You already have the maximum number of open support requests"),
    TICKET_CLOSED(1014, "This support request is closed"),
    NOT_A_MEMBER(1015, "Join Atlas Rewards first"),
    INSUFFICIENT_BEANS(1016, "Not enough beans for this reward"),
    EVENT_NOT_ACTIVE(1017, "No event is running right now"),
    DOOR_NOT_OPEN(1018, "This door cannot be opened today"),
    NOT_IN_SPACE(1019, "Join this space to post and comment"),
    CONTENT_REJECTED(1020, "This post cannot be published"),
    POSTING_TOO_FAST(1021, "You are posting too fast, please wait a minute"),
    FLASH_NOT_LIVE(1022, "This flash drop is not on right now"),
    FLASH_SOLD_OUT(1023, "All cups in this flash drop are gone"),
    FLASH_NO_CLAIM(1024, "You have no cup reserved in this flash drop"),
    WALLET_LIMIT(1025, "Your wallet cannot hold that much");

    private final int code;
    private final String message;
}