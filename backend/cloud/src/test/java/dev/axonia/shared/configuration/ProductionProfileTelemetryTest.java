package dev.axonia.shared.configuration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.otlp.OtlpMetricsExportAutoConfiguration;
import org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.OtlpTracingAutoConfiguration;
import org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.OtlpLoggingAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;

import io.micrometer.registry.otlp.OtlpMeterRegistry;
import io.opentelemetry.exporter.otlp.http.logs.OtlpHttpLogRecordExporter;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the {@code PROD} profile does with the telemetry variables it has not been given yet.
 *
 * <p>
 * Nothing else in this repository activates {@code PROD}, and a full {@code @SpringBootTest} on it would need real
 * database and Flyway credentials, so this loads the real {@code application.properties} and
 * {@code application-PROD.properties} through {@link ConfigDataApplicationContextInitializer} and registers only the
 * three OTLP auto-configurations plus {@link TelemetryConfig}. Every other placeholder in that file - the database URL,
 * the mail password, the object store keys - is resolved lazily by whatever binds it, and nothing here binds them.
 *
 * <p>
 * The point is that it reads the shipped file rather than a copy. A test that restated the telemetry block would go on
 * passing after that block changed, and this is the one property file no other test can execute. {@link #ENDPOINT} is
 * the literal that file hardcodes: a change there without a matching change here fails this test rather than only
 * showing up as spans landing nowhere in production.
 *
 * <p>
 * {@code AXONIA_TELEMETRY_ENABLED} is spelled here as the environment variable name rather than as
 * {@code axonia.telemetry.enabled}, deliberately: that is what the file's placeholder reads, so a rename on either side
 * fails here rather than in production. {@code OTEL_EXPORTER_AUTH} is the only other externally-driven variable left;
 * the endpoint is not one.
 */
class ProductionProfileTelemetryTest {

    private static final String ENDPOINT = "https://otlp-gateway-prod-eu-central-0.grafana.net/otlp";

    private static final String AUTH = "Basic abc";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(ProductionProfileTelemetryTest::withTheProductionProfileLoaded)
            .withConfiguration(
                    AutoConfigurations.of(MetricsAutoConfiguration.class, OtlpMetricsExportAutoConfiguration.class,
                            OtlpTracingAutoConfiguration.class, OtlpLoggingAutoConfiguration.class))
            .withUserConfiguration(TelemetryConfig.class);

    private final ApplicationContextRunner configured = runner.withPropertyValues("AXONIA_TELEMETRY_ENABLED=true",
            "OTEL_EXPORTER_AUTH=" + AUTH);

    /**
     * The state production is in until the Grafana Cloud stack is provisioned, and the one a push to {@code main}
     * deploys unattended. It has to boot, and it has to build no exporter: an exporter aimed at a real endpoint with no
     * credential would batch and retry against a collector refusing every request for the life of the process. The
     * endpoint itself is present regardless - it is a literal, not a variable - which is exactly what proves the
     * exporters are gated on the switch and not on the endpoint being set.
     */
    @Test
    void bootsWithNoneOfTheTelemetryVariablesSet() {

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            var telemetry = context.getBean(TelemetryProperties.class);
            assertThat(telemetry.enabled()).isFalse();
            assertThat(telemetry.endpoint()).isEqualTo(ENDPOINT);
            assertThat(telemetry.auth()).isEmpty();
            assertThat(context).doesNotHaveBean(OtlpHttpSpanExporter.class);
            assertThat(context).doesNotHaveBean(OtlpHttpLogRecordExporter.class);
            assertThat(context).doesNotHaveBean(OtlpMeterRegistry.class);
        });
    }

    /** The switch and the credential are the whole of switching telemetry on; the endpoint asks nothing of Railway. */
    @Test
    void exportsAllThreeSignalsOnceEnabledWithAuthSet() {

        configured.run(context -> {
            assertThat(context).hasNotFailed();
            var telemetry = context.getBean(TelemetryProperties.class);
            assertThat(telemetry.enabled()).isTrue();
            assertThat(telemetry.endpoint()).isEqualTo(ENDPOINT);
            assertThat(telemetry.auth()).isEqualTo(AUTH);
            var environment = context.getEnvironment();
            assertThat(environment.getProperty("management.opentelemetry.tracing.export.otlp.endpoint"))
                    .isEqualTo(ENDPOINT + "/v1/traces");
            assertThat(environment.getProperty("management.otlp.metrics.export.url"))
                    .isEqualTo(ENDPOINT + "/v1/metrics");
            assertThat(environment.getProperty("management.opentelemetry.logging.export.otlp.endpoint"))
                    .isEqualTo(ENDPOINT + "/v1/logs");
            assertThat(context).hasSingleBean(OtlpHttpSpanExporter.class);
            assertThat(context).hasSingleBean(OtlpHttpLogRecordExporter.class);
            assertThat(context).hasSingleBean(OtlpMeterRegistry.class);
        });
    }

    /**
     * The one half-set state left: the switch on with no credential. Booting on it would authenticate with nothing, and
     * say so only by every export being refused 401 by the collector, with no local symptom to notice.
     */
    @Test
    void refusesToStartWhenSwitchedOnWithAuthUnset() {

        runner.withPropertyValues("AXONIA_TELEMETRY_ENABLED=true").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().isInstanceOf(BindValidationException.class)
                    .hasMessageContaining("fullyConfiguredWhenEnabled");
        });
    }

    private static void withTheProductionProfileLoaded(ConfigurableApplicationContext context) {

        context.getEnvironment().setActiveProfiles("PROD");
        new ConfigDataApplicationContextInitializer().initialize(context);
    }
}
