package dev.axonia.support.configuration;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.context.properties.bind.validation.ValidationBindHandler;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Spring Boot's own {@code MailProperties} owns this prefix and validates nothing, so an absent deployment variable
 * would bind the literal {@code ${...}} text and fail only on the first report a member ever files. This second binding
 * exists to turn that into a refused boot.
 */
class MailCredentialTest {

    /**
     * {@code bindOrCreate}, not {@code bind}, because that is what Spring itself uses to build a
     * {@code @ConfigurationProperties} bean: a prefix carrying a host but no password must yield an instance with a
     * null password, not an empty result.
     */
    private static MailCredential bind(Map<String, Object> properties) {

        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var binder = new Binder(new MapConfigurationPropertySource(properties));
        return binder.bindOrCreate("spring.mail", Bindable.of(MailCredential.class),
                new ValidationBindHandler(validator));
    }

    @Test
    void bindsAResolvedPassword() {

        assertThat(bind(Map.of("spring.mail.password", "re_a_real_key")).password()).isEqualTo("re_a_real_key");
    }

    @Test
    void refusesAnUnresolvedPlaceholderAsThePassword() {

        assertThatThrownBy(() -> bind(Map.of("spring.mail.password", "${SMTP_PASSWORD}"))).rootCause()
                .isInstanceOf(BindValidationException.class).hasMessageContaining("password")
                .hasMessageContaining("must be a resolved value, not an unresolved property placeholder");
    }

    /** Every local and test context has no SMTP credential at all, and must bind rather than fail. */
    @Test
    void acceptsAContextWithNoPasswordAtAll() {

        assertThat(bind(Map.of("spring.mail.host", "localhost")).password()).isNull();
    }
}
