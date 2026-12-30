package dev.axonia.media.configuration;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;

import dev.axonia.media.adapter.out.storage.S3MediaStorage;
import dev.axonia.media.api.AbsoluteMediaLinks;
import dev.axonia.media.api.MediaLinks;
import dev.axonia.media.api.MediaStorage;
import dev.axonia.shared.api.metrics.IntegrationMetrics;
import dev.axonia.shared.configuration.PublicUrlProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.type;

/**
 * What the shipped {@code PROD} profile builds for media, read through the real {@code application.properties} and
 * {@code application-PROD.properties}: the Cloud's store and bucket, the image addresses on the Cloud's own origin, and
 * a refused boot when Railway lacks either credential.
 */
class ProductionMediaStorageTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(ProductionMediaStorageTest::withTheProductionProfileLoaded)
            .withBean(IntegrationMetrics.class, () -> new IntegrationMetrics(new SimpleMeterRegistry()))
            .withUserConfiguration(BaseUrl.class, MediaConfig.class);

    @Test
    void buildsTheObjectStoreAdapterAgainstTheCloudsStore() {

        // given
        var configured = runner.withPropertyValues("MEDIA_S3_ACCESS_KEY=access", "MEDIA_S3_SECRET_KEY=secret");

        // when
        configured.run(context -> {
            // then
            assertThat(context).hasNotFailed();
            var storage = context.getBean(MediaStorage.class);
            assertThat(storage).isInstanceOf(S3MediaStorage.class).extracting("bucket").isEqualTo("axonia");
            assertThat(storage).extracting("s3Client", type(S3Client.class))
                    .extracting(client -> client.serviceClientConfiguration().endpointOverride().orElseThrow())
                    .isEqualTo(URI.create("https://8377711659499fd311a7f677fa37955d.r2.cloudflarestorage.com"));
            assertThat(storage).extracting("s3Client", type(S3Client.class)).satisfies(client -> {
                assertThat(client.serviceClientConfiguration().region()).isEqualTo(Region.of("auto"));
                assertThat(client.serviceClientConfiguration().credentialsProvider())
                        .isInstanceOf(StaticCredentialsProvider.class);
            });
            assertThat(context.getBean(MediaStorageProperties.class).s3())
                    .extracting(MediaStorageProperties.S3::pathStyle, MediaStorageProperties.S3::region)
                    .containsExactly(false, null);
            assertThat(context.getBean(MediaLinks.class).urlFor("avatars/a.png"))
                    .isEqualTo("/public/media/avatars/a.png");
        });
    }

    /** The mail shell renders a badge only from an absolute {@code http} or {@code https} address. */
    @Test
    void aCommunityBadgeInAMailIsAnAbsoluteAddressOnTheCloudsOwnOrigin() {

        // given
        var configured = runner.withPropertyValues("MEDIA_S3_ACCESS_KEY=access", "MEDIA_S3_SECRET_KEY=secret");

        // when / then
        configured.run(context -> assertThat(context.getBean(AbsoluteMediaLinks.class)
                .urlFor("communities/7/badge/3f2b8c1e-5d4a-4b6c-9e8f-0a1b2c3d4e5f.png")).isEqualTo(
                        "https://axonia.dev/public/media/communities/7/badge/3f2b8c1e-5d4a-4b6c-9e8f-0a1b2c3d4e5f.png"));
    }

    @Test
    void refusesToBootWithoutTheCredentials() {

        // when / then
        runner.run(context -> assertThat(context).hasFailed().getFailure().rootCause()
                .isInstanceOf(BindValidationException.class).hasMessageContaining("app.media.s3.accessKey")
                .hasMessageContaining("app.media.s3.secretKey"));
    }

    /**
     * An emptied Railway variable binds as an empty value, not as a missing one, so it must not fall through to the
     * platform's identity, which Railway does not give the process.
     */
    @Test
    void refusesToBootWithCredentialsSetToAnEmptyValue() {

        // given
        var configured = runner.withPropertyValues("MEDIA_S3_ACCESS_KEY=", "MEDIA_S3_SECRET_KEY=");

        // when / then
        configured.run(context -> assertThat(context).hasFailed().getFailure()
                .hasStackTraceContaining("must be set together"));
    }

    /**
     * The process environment is taken out, so a developer who exports the credentials locally still sees the boot
     * refused without them.
     */
    private static void withTheProductionProfileLoaded(ConfigurableApplicationContext context) {

        context.getEnvironment().setActiveProfiles("PROD");
        context.getEnvironment().getPropertySources()
                .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        new ConfigDataApplicationContextInitializer().initialize(context);
    }

    /** Binds {@code axonia.public-base-url} from the real files, as the application's own configuration does. */
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(PublicUrlProperties.class)
    static class BaseUrl {
    }
}
