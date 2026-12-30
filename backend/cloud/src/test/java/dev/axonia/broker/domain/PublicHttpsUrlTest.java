package dev.axonia.broker.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicHttpsUrlTest {

    @ParameterizedTest
    @ValueSource(strings = {"https://100.64.0.1/metadata", "https://0177.0.0.1/metadata", "https://8.8.8.08/metadata",
            "https://0x7f.0.0.1/metadata", "https://0x7f000001/metadata", "https://2130706433/metadata",
            "https://127.1/metadata", "https://[fd00::1]/metadata", "https://10.0.0.5/metadata"})
    void refusesALiteralThatIsPrivateOrNotCanonical(String url) {

        assertThatThrownBy(() -> PublicHttpsUrl.require(url, "URL_INVALID", "The URL"))
                .isInstanceOf(ValidationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://8.8.8.8/metadata", "https://[2001:4860:4860::8888]/metadata"})
    void acceptsAPublicLiteral(String url) {

        assertThat(PublicHttpsUrl.violationOf(url, "The URL")).isNull();
    }

    @Test
    void acceptsAHostThatDoesNotResolve() {

        assertThat(PublicHttpsUrl.violationOf("https://idp.invalid/metadata", "The URL")).isNull();
    }
}
