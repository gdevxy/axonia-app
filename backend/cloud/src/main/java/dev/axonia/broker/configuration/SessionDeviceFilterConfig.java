package dev.axonia.broker.configuration;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import dev.axonia.broker.adapter.in.web.SessionDeviceFilter;
import dev.axonia.broker.adapter.out.redis.RedisSessionDevices;
import dev.axonia.broker.application.SessionDeviceRecorder;
import dev.axonia.broker.application.port.out.SessionDevices;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.shared.api.cache.RecentlySeen;

/**
 * Registers {@link SessionDeviceFilter} in the plain servlet chain at lowest precedence, after Spring Security's, so
 * the caller is already authenticated when it runs. See its sibling {@code UserProvisioningFilterConfig}.
 *
 * <p>
 * Also the home of {@link SessionDeviceProperties}, which {@link RedisSessionDevices} binds: this filter and that
 * adapter are the only two collaborators in the {@code SessionDevices} write path, and both belong together rather than
 * beside the unrelated Keycloak admin client.
 */
@Configuration
@EnableConfigurationProperties(SessionDeviceProperties.class)
public class SessionDeviceFilterConfig {

    @Bean
    FilterRegistrationBean<SessionDeviceFilter> sessionDeviceFilter(SessionDevices sessionDevices,
            ClaimsReader claimsReader, Clock clock) {

        var recorder = new SessionDeviceRecorder(sessionDevices,
                new RecentlySeen(SessionDeviceRecorder.RESEEN_AFTER, SessionDeviceRecorder.MAX_CACHE_SIZE, clock));
        var registration = new FilterRegistrationBean<>(new SessionDeviceFilter(recorder, claimsReader));
        registration.setOrder(Ordered.LOWEST_PRECEDENCE);
        return registration;
    }
}
