package dev.axonia.support.configuration;

import java.time.Instant;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;

import static org.assertj.core.api.Assertions.assertThat;

class SupportConfigTest {

    private final SupportConfig config = new SupportConfig();

    @Test
    void withNoBuildInfoTheSupplierDegradesToAReadableMarker() {

        ObjectProvider<BuildProperties> noBuildInfo = fixedProvider(null);

        assertThat(config.supportBuildId(noBuildInfo).supplier().get()).isEqualTo("development");
    }

    @Test
    void withBuildInfoTheSupplierCombinesVersionAndTime() {

        var raw = new Properties();
        raw.setProperty("version", "1.2.3");
        raw.setProperty("time", "2026-07-29T12:00:00Z");
        var provider = fixedProvider(new BuildProperties(raw));

        assertThat(config.supportBuildId(provider).supplier().get())
                .isEqualTo("1.2.3-" + Instant.parse("2026-07-29T12:00:00Z"));
    }

    /**
     * A fake rather than a mock: {@link ObjectProvider}'s methods are all default, so it has no abstract method to
     * mock, but it is trivial to fix {@code getIfAvailable()} to a known value.
     */
    private static ObjectProvider<BuildProperties> fixedProvider(BuildProperties value) {

        return new ObjectProvider<>() {
            @Override
            public BuildProperties getIfAvailable() {

                return value;
            }
        };
    }
}
