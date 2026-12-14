package com.atlas.order.vo;

/** Opening hours and whether orders are accepted right now (shown by the front end). */
public record StoreStatusVO(String hours, int openHour, int closeHour, String zone, boolean openNow) {
}
