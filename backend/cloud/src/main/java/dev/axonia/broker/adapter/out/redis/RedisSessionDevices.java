package dev.axonia.broker.adapter.out.redis;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.broker.application.port.out.SessionDevices;
import dev.axonia.broker.configuration.SessionDeviceProperties;
import dev.axonia.broker.domain.DeviceLabel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The devices behind a member's sessions, held in Redis under the identity provider's own session ids.
 *
 * <p>
 * Redis rather than Postgres because a session's device has exactly the lifetime of the session: it is worthless the
 * instant the session ends, its only reader is the member already looking at it, and an expiry does for free what a
 * table would need a swept column to do. That also keeps it out of ADR-0017's apparatus, which is a consequence the
 * design document argues for rather than a gap - see the spec for what bounds it.
 *
 * <p>
 * There is deliberately no circuit breaker here, unlike {@code RedisRateLimitStore}. The filter that feeds this
 * debounces to one write per session per ten minutes, so even a hung Redis costs its timeout at that rate rather than
 * on every request. If that assumption ever breaks, the rate limiter's breaker is the pattern to reach for, and this
 * paragraph is the record of why it was not reached for first.
 *
 * <p>
 * A {@code null} session id is skipped rather than keyed on. {@code SignedInSession} permits a null id and
 * {@code SignedInSessionService}'s comparator sorts such a row last instead of failing the page, so the one component
 * that turns ids into keys must not be the one that turns that tolerated shape into a key reading {@code …:null}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisSessionDevices implements SessionDevices {

    private static final String PREFIX = "axonia:session-device:";

    private final StringRedisTemplate redis;
    private final SessionDeviceProperties properties;

    @Override
    public void record(String sessionId, DeviceLabel label) {

        if (sessionId == null) {
            return;
        }
        try {
            redis.opsForValue().set(PREFIX + sessionId, label.value(), properties.ttl());
        } catch (DataAccessException unavailable) {
            log.debug("Could not record a session device", unavailable);
        }
    }

    @Override
    public Map<String, DeviceLabel> labels(Collection<String> sessionIds) {

        var ids = sessionIds.stream().filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            return paired(ids, redis.opsForValue().multiGet(ids.stream().map(id -> PREFIX + id).toList()));
        } catch (DataAccessException unavailable) {
            log.debug("Could not read session devices", unavailable);
            return Map.of();
        }
    }

    @Override
    public void forget(Collection<String> sessionIds) {

        var keys = sessionIds.stream().filter(Objects::nonNull).map(id -> PREFIX + id).toList();
        if (keys.isEmpty()) {
            return;
        }
        try {
            redis.delete(keys);
        } catch (DataAccessException unavailable) {
            log.debug("Could not forget session devices", unavailable);
        }
    }

    private static Map<String, DeviceLabel> paired(List<String> ids, List<String> values) {

        if (values == null) {
            return Map.of();
        }
        var labels = new HashMap<String, DeviceLabel>();
        for (var index = 0; index < ids.size(); index++) {
            var value = values.get(index);
            if (value != null) {
                labels.put(ids.get(index), new DeviceLabel(value));
            }
        }
        return Map.copyOf(labels);
    }
}
