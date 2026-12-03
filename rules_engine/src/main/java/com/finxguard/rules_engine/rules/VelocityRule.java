package com.finxguard.rules_engine.rules;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class VelocityRule extends AbstractFraudRule {

    private final StringRedisTemplate redisTemplate;

    public VelocityRule(StringRedisTemplate redisTemplate) {
        super("VELOCITY_RULE");
        this.redisTemplate = redisTemplate;
    }

    @Override
    public int evaluate(
            String userId,
            Double amount,
            String country,
            String deviceId,
            String merchantCategory) {
        return evaluate(userId, 5);
    }

    public int evaluate(String userId, int threshold) {
        return evaluate(userId, threshold, 60);
    }

    public int evaluate(String userId, int threshold, int windowSeconds) {
        int safeThreshold = Math.max(1, threshold);
        int safeWindow = Math.max(10, windowSeconds);
        String key1m = "velocity:1m:" + userId;
        Long count1m = redisTemplate.opsForValue().increment(key1m);
        if (count1m != null && count1m == 1) {
            redisTemplate.expire(key1m, Duration.ofSeconds(safeWindow));
        }

        String key10m = "velocity:10m:" + userId;
        Long count10m = redisTemplate.opsForValue().increment(key10m);
        if (count10m != null && count10m == 1) {
            redisTemplate.expire(key10m, Duration.ofSeconds(Math.max(600, safeWindow * 10L)));
        }

        if (count1m != null && count1m > safeThreshold) {
            return 30; // High 1m velocity
        }
        if (count10m != null && count10m > safeThreshold * 3) {
            return 20; // High 10m velocity
        }
        return 0;
    }
}
