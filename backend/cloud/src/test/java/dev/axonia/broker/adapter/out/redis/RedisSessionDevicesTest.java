package dev.axonia.broker.adapter.out.redis;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import dev.axonia.broker.configuration.SessionDeviceProperties;
import dev.axonia.broker.domain.DeviceLabel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * One static container, never per-method: this suite has a history of exhausting shared Testcontainers resources when
 * contexts multiply.
 */
@Testcontainers
class RedisSessionDevicesTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8.8-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory factory;

    private StringRedisTemplate redis;
    private RedisSessionDevices devices;

    @BeforeEach
    void connect() {

        if (factory == null) {
            factory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
            factory.afterPropertiesSet();
        }
        redis = new StringRedisTemplate(factory);
        redis.getConnectionFactory().getConnection().serverCommands().flushAll();
        devices = new RedisSessionDevices(redis, new SessionDeviceProperties(Duration.ofDays(60)));
    }

    @Test
    void readsBackWhatItRecorded() {

        devices.record("session-a", new DeviceLabel("Chrome on macOS"));

        assertThat(devices.labels(List.of("session-a")))
                .containsExactly(entry("session-a", new DeviceLabel("Chrome on macOS")));
    }

    @Test
    void givesEveryRecordAnExpirySoNoLabelOutlivesTheSessionIndefinitely() {

        devices.record("session-a", new DeviceLabel("Chrome on macOS"));

        assertThat(redis.getExpire("axonia:session-device:session-a")).isGreaterThan(0);
    }

    @Test
    void omitsSessionsItHasNothingFor() {

        devices.record("session-a", new DeviceLabel("Chrome on macOS"));

        assertThat(devices.labels(List.of("session-a", "session-b"))).containsOnlyKeys("session-a");
    }

    @Test
    void answersNothingForAnEmptyOrAllNullIdCollection() {

        assertThat(devices.labels(List.of())).isEmpty();
        assertThat(devices.labels(Arrays.asList((String) null, null))).isEmpty();
    }

    @Test
    void toleratesTheNullSessionIdThatSignedInSessionPermitsOnRead() {

        // record() can never produce this key - it guards against a null id itself - so it is planted directly to
        // prove the null id is never turned into a lookup, not merely that nothing happens to be there.
        redis.opsForValue().set("axonia:session-device:null", "Planted on the literal null key");
        devices.record("session-a", new DeviceLabel("Chrome on macOS"));

        assertThat(devices.labels(Arrays.asList("session-a", null)))
                .containsExactly(entry("session-a", new DeviceLabel("Chrome on macOS")));
    }

    @Test
    void toleratesTheNullSessionIdThatSignedInSessionPermitsOnWrite() {

        devices.record(null, new DeviceLabel("Chrome on macOS"));

        assertThat(redis.hasKey("axonia:session-device:null")).isFalse();
    }

    @Test
    void toleratesTheNullSessionIdThatSignedInSessionPermitsOnForget() {

        devices.record("session-a", new DeviceLabel("Chrome on macOS"));

        devices.forget(Arrays.asList("session-a", null));

        assertThat(devices.labels(List.of("session-a"))).isEmpty();
    }

    @Test
    void forgetsWhatASessionEndingLeavesBehind() {

        devices.record("session-a", new DeviceLabel("Chrome on macOS"));
        devices.record("session-b", new DeviceLabel("Safari on iOS"));

        devices.forget(Set.of("session-a"));

        assertThat(devices.labels(List.of("session-a", "session-b"))).containsOnlyKeys("session-b");
    }

    @Test
    void isANoOpForAnEmptyOrAllNullIdCollectionOnForget() {

        devices.record("session-a", new DeviceLabel("Chrome on macOS"));

        devices.forget(List.of());
        devices.forget(Arrays.asList((String) null, null));

        assertThat(devices.labels(List.of("session-a"))).containsOnlyKeys("session-a");
    }

    @Test
    void answersNothingRatherThanFailingWhenRedisIsUnreachable() {

        var unreachable = new LettuceConnectionFactory("127.0.0.1", 1);
        unreachable.afterPropertiesSet();
        var offline = new RedisSessionDevices(new StringRedisTemplate(unreachable),
                new SessionDeviceProperties(Duration.ofDays(60)));

        offline.record("session-a", new DeviceLabel("Chrome on macOS"));
        offline.forget(Set.of("session-a"));

        assertThat(offline.labels(List.of("session-a"))).isEmpty();
    }

    @Test
    void toleratesAMultiGetAnsweringNullRatherThanAnEmptyList() {

        // multiGet is declared @Nullable by Spring Data and answers null when the template runs in pipeline or
        // transaction mode - a mode this adapter never enters today, which is exactly why no container test reaches
        // this path. The tolerance has to stay anyway: an NPE here is not a DataAccessException, so it would escape
        // the fail-open catch and take the sessions page down with a 500 instead of degrading to no labels.
        var template = mock(StringRedisTemplate.class);
        var values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        when(values.multiGet(anyCollection())).thenReturn(null);
        var pipelined = new RedisSessionDevices(template, new SessionDeviceProperties(Duration.ofDays(60)));

        assertThat(pipelined.labels(List.of("session-a"))).isEmpty();
    }
}
