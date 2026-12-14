package com.atlas.flash.vo;

/**
 * The answer to a tap that got a cup.
 *
 * @param result WON (this tap got it) or ALREADY (an earlier tap did; one cup per customer)
 */
public record GrabVO(String result, DropVO drop) {
}
