package com.atlas.flash.store;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The cups and claims of every run, in Redis. Each step is ONE Lua script, which Redis runs atomically: no
 * other command runs in between, so "check the cups, take one, remember who took it" cannot interleave with
 * another customer's tap. That is what makes "exactly N cups, at most one each" hold under any crowd,
 * without a lock and without a database.
 *
 * <p>Keys of a run (the {@code {instance}} braces keep them in one slot if Redis is ever clustered):
 * <ul>
 *   <li>{@code flash:{instance}:stock}: cups left (created with the run's cups on the first grab);</li>
 *   <li>{@code flash:{instance}:holders}: customer id -> {@code HELD:<until ms>} (won, order not placed yet)
 *       or {@code USED:<order no>} (turned into an order);</li>
 *   <li>{@code flash:{instance}:expiry}: held claims by deadline, so expired ones are found quickly;</li>
 *   <li>{@code flash:{instance}:soldout}: when the last cup went (ms), for "sold out in 4.2 s".</li>
 * </ul>
 * All keys expire two days after the run, so nothing needs cleaning up.
 */
@Component
@RequiredArgsConstructor
public class FlashStore {

    public static final long KEY_TTL_SECONDS = 2 * 24 * 3600;

    /** KEYS: stock, holders, expiry, soldout. ARGV: customer, cups, now ms, hold-until ms, ttl s. */
    private static final DefaultRedisScript<List> GRAB = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then
              redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[5])
            end
            local mine = redis.call('HGET', KEYS[2], ARGV[1])
            if mine then
              if string.sub(mine, 1, 5) == 'HELD:' and tonumber(string.sub(mine, 6)) <= tonumber(ARGV[3]) then
                -- an earlier win that ran out: its cup goes back before this tap is counted
                redis.call('HDEL', KEYS[2], ARGV[1])
                redis.call('ZREM', KEYS[3], ARGV[1])
                redis.call('INCR', KEYS[1])
              else
                return {'ALREADY', mine, redis.call('GET', KEYS[1])}
              end
            end
            local left = tonumber(redis.call('GET', KEYS[1]))
            if left <= 0 then
              return {'SOLD_OUT', '', '0'}
            end
            left = redis.call('DECR', KEYS[1])
            local state = 'HELD:' .. ARGV[4]
            redis.call('HSET', KEYS[2], ARGV[1], state)
            redis.call('ZADD', KEYS[3], ARGV[4], ARGV[1])
            redis.call('EXPIRE', KEYS[2], ARGV[5])
            redis.call('EXPIRE', KEYS[3], ARGV[5])
            if left == 0 then
              redis.call('SET', KEYS[4], ARGV[3], 'NX', 'EX', ARGV[5])
            end
            return {'WON', state, tostring(left)}
            """, List.class);

    /** KEYS: holders, expiry. ARGV: customer, order no, now ms. HELD -> USED:<order no>, once. */
    private static final DefaultRedisScript<String> USE = new DefaultRedisScript<>("""
            local mine = redis.call('HGET', KEYS[1], ARGV[1])
            if not mine then
              return 'NONE'
            end
            if string.sub(mine, 1, 5) == 'USED:' then
              if mine == 'USED:' .. ARGV[2] then
                return 'OK'
              end
              return 'USED'
            end
            if tonumber(string.sub(mine, 6)) <= tonumber(ARGV[3]) then
              return 'EXPIRED'
            end
            redis.call('HSET', KEYS[1], ARGV[1], 'USED:' .. ARGV[2])
            redis.call('ZREM', KEYS[2], ARGV[1])
            return 'OK'
            """, String.class);

    /**
     * KEYS: stock, holders, expiry. ARGV: customer, expected state, now ms. The cup goes back only if the
     * claim is still in the expected state ('HELD', 'EXPIRED' = held and past its deadline, or
     * 'USED:<order no>'), so a repeated or late release gives nothing back twice.
     */
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            local mine = redis.call('HGET', KEYS[2], ARGV[1])
            if not mine then
              return 0
            end
            local held = string.sub(mine, 1, 5) == 'HELD:'
            if ARGV[2] == 'HELD' then
              if not held then return 0 end
            elseif ARGV[2] == 'EXPIRED' then
              if (not held) or tonumber(string.sub(mine, 6)) > tonumber(ARGV[3]) then return 0 end
            elseif mine ~= ARGV[2] then
              return 0
            end
            redis.call('HDEL', KEYS[2], ARGV[1])
            redis.call('ZREM', KEYS[3], ARGV[1])
            redis.call('INCR', KEYS[1])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;

    public enum Outcome { WON, ALREADY, SOLD_OUT }

    /**
     * @param state the customer's claim after the tap: {@code HELD:<until ms>} or {@code USED:<order no>};
     *              empty when sold out
     */
    public record Grab(Outcome outcome, String state, int left) {
    }

    /** A run as the customer sees it; {@code mine} is null without a claim. */
    public record Snapshot(int left, Long soldOutAt, String mine) {
    }

    public Grab grab(String instance, long customer, int cups, long now, long holdUntil) {
        List<?> r = redis.execute(GRAB, List.of(stock(instance), holders(instance), expiry(instance), soldOut(instance)),
                String.valueOf(customer), String.valueOf(cups), String.valueOf(now), String.valueOf(holdUntil),
                String.valueOf(KEY_TTL_SECONDS));
        return new Grab(Outcome.valueOf(String.valueOf(r.get(0))), String.valueOf(r.get(1)),
                Integer.parseInt(String.valueOf(r.get(2))));
    }

    /** Turns a held claim into an order's: "OK", "NONE", "USED" (by another order) or "EXPIRED". */
    public String use(String instance, long customer, String orderNo, long now) {
        return redis.execute(USE, List.of(holders(instance), expiry(instance)),
                String.valueOf(customer), orderNo, String.valueOf(now));
    }

    /** Gives a cup back if the claim is in {@code expected} state; true if this call gave it back. */
    public boolean release(String instance, long customer, String expected, long now) {
        Long r = redis.execute(RELEASE, List.of(stock(instance), holders(instance), expiry(instance)),
                String.valueOf(customer), expected, String.valueOf(now));
        return r != null && r == 1L;
    }

    public Snapshot snapshot(String instance, int cups, Long customer) {
        String left = redis.opsForValue().get(stock(instance));
        String soldOutAt = redis.opsForValue().get(soldOut(instance));
        Object mine = customer == null ? null : redis.opsForHash().get(holders(instance), String.valueOf(customer));
        return new Snapshot(left == null ? cups : Integer.parseInt(left),
                soldOutAt == null ? null : Long.parseLong(soldOutAt),
                mine == null ? null : mine.toString());
    }

    /**
     * Gives back every held cup whose order was not placed in time, in every run that has held claims.
     * Returns the cups given back per run (runs with none are left out).
     */
    public Map<String, Integer> releaseExpired(long now) {
        Map<String, Integer> released = new LinkedHashMap<>();
        List<String> keys = new ArrayList<>();
        try (Cursor<String> cursor = redis.scan(ScanOptions.scanOptions().match("flash:{*}:expiry").count(100).build())) {
            cursor.forEachRemaining(keys::add);
        }
        for (String key : keys) {
            String instance = key.substring(key.indexOf('{') + 1, key.lastIndexOf('}'));
            Set<String> due = redis.opsForZSet().rangeByScore(key, 0, now);
            int count = 0;
            for (String customer : due == null ? Set.<String>of() : due) {
                if (release(instance, Long.parseLong(customer), "EXPIRED", now)) {
                    count++;
                }
            }
            if (count > 0) {
                released.put(instance, count);
            }
        }
        return released;
    }

    static String stock(String instance) {
        return "flash:{" + instance + "}:stock";
    }

    static String holders(String instance) {
        return "flash:{" + instance + "}:holders";
    }

    static String expiry(String instance) {
        return "flash:{" + instance + "}:expiry";
    }

    static String soldOut(String instance) {
        return "flash:{" + instance + "}:soldout";
    }
}
