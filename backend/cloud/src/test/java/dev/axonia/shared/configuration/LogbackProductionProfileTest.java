package dev.axonia.shared.configuration;

import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The PROD console encoder is a {@code StructuredLogEncoder}, and {@code StructuredLogEncoder.start()} throws "Format
 * has not been set" on a blank format. That format comes from {@code CONSOLE_LOG_STRUCTURED_FORMAT}, which
 * {@code defaults.xml} defaults to the empty string, so the only thing standing between PROD and a boot that dies
 * inside logging initialization is one line in {@code application-PROD.properties}. Nothing else in this suite reads
 * that file, and no test anywhere activates the PROD profile, so the coupling is asserted here or not at all. The
 * profile is the Cloud's, so this test goes where it goes.
 */
class LogbackProductionProfileTest {

    @Test
    void prodSuppliesTheStructuredConsoleFormatThatItsEncoderRefusesToStartWithout() {

        assertThat(prodProperties().getProperty("logging.structured.format.console")).isNotBlank();
    }

    private static Properties prodProperties() {

        var properties = new Properties();
        try (var stream = new ClassPathResource("application-PROD.properties").getInputStream()) {
            properties.load(stream);
        } catch (Exception e) {
            throw new AssertionError("application-PROD.properties could not be read", e);
        }
        return properties;
    }
}
