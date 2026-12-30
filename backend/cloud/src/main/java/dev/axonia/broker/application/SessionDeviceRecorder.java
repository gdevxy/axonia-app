package dev.axonia.broker.application;

import java.time.Duration;

import dev.axonia.broker.application.port.out.SessionDevices;
import dev.axonia.broker.domain.DeviceLabel;
import dev.axonia.shared.api.cache.RecentlySeen;
import lombok.RequiredArgsConstructor;

/**
 * Records the device behind an identity-provider session, at most once per {@link #RESEEN_AFTER} per session, and only
 * for a user agent that names a device.
 */
@RequiredArgsConstructor
public class SessionDeviceRecorder {

    public static final Duration RESEEN_AFTER = Duration.ofMinutes(10);
    public static final int MAX_CACHE_SIZE = 10_000;

    private final SessionDevices sessionDevices;
    private final RecentlySeen recentlySeen;

    public void seen(String sessionId, String userAgent) {

        if (sessionId == null || !recentlySeen.isDue(sessionId)) {
            return;
        }
        DeviceLabel.of(userAgent).ifPresent(label -> sessionDevices.record(sessionId, label));
        recentlySeen.remember(sessionId);
    }
}
