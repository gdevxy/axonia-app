package dev.axonia.support.configuration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.context.properties.bind.validation.ValidationBindHandler;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import dev.axonia.support.domain.ReportCategory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The configuration binder does NOT fail on an unresolved ${...} placeholder; it hands over the literal placeholder
 * text as if it were the value. For the intake marker that is the whole guard silently becoming a constant every
 * spammer who ever sees one mail could reproduce, and for the API key it is a boot that looks healthy and cannot send.
 * So both carry a Pattern rejecting anything that still looks like a placeholder.
 */
class SupportPropertiesTest {

    private static java.util.Map<String, Object> validProperties() {

        return new java.util.HashMap<>(java.util.Map.of("axonia.support.incident-address", "incidents@example.test",
                "axonia.support.enhancement-address", "features@example.test", "axonia.support.from-address",
                "reports@example.test", "axonia.support.intake-marker", "0123456789abcdef0123456789abcdef"));
    }

    private static SupportProperties bind(java.util.Map<String, Object> properties) {

        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var binder = new Binder(new MapConfigurationPropertySource(properties));
        return binder.bind("axonia.support", Bindable.of(SupportProperties.class), new ValidationBindHandler(validator))
                .get();
    }

    /**
     * Pins the rejection to the field and constraint it is meant to protect, the way
     * {@code EdgeGateWiringTest.assertValidationRejected} does for the equivalent {@code EdgeProperties} path.
     * {@code isInstanceOf(BindValidationException.class)} alone would pass for ANY constraint violation on ANY field,
     * which is exactly what let a {@code Pattern} rejection become indistinguishable from a {@code Size} one.
     */
    private static void assertValidationRejected(java.util.Map<String, Object> properties, String field,
            String message) {

        assertThatThrownBy(() -> bind(properties)).rootCause().isInstanceOf(BindValidationException.class)
                .hasMessageContaining(field).hasMessageContaining(message);
    }

    @Test
    void bindsAValidConfigurationAndRoutesEachCategoryToItsOwnAddress() {

        var bound = bind(validProperties());

        assertThat(bound.addressFor(ReportCategory.INCIDENT)).isEqualTo("incidents@example.test");
        assertThat(bound.addressFor(ReportCategory.ENHANCEMENT)).isEqualTo("features@example.test");
    }

    /**
     * The fixture must be at least 32 characters while still looking like an unresolved placeholder: shorter, and
     * {@code Size} alone would explain the rejection just as well as {@code Pattern} does, and the test would keep
     * passing even if {@code Pattern} were dropped from {@code intakeMarker}.
     */
    @Test
    void refusesAnUnresolvedPlaceholderAsTheIntakeMarker() {

        var properties = validProperties();
        properties.put("axonia.support.intake-marker", "${AXONIA_SUPPORT_INTAKE_MARKER_PLACEHOLDER}");

        assertValidationRejected(properties, "intakeMarker",
                "must be a resolved value, not an unresolved property placeholder");
    }

    /** A short marker is a guessable marker, and the marker is the only thing guarding the intake pipe. */
    @Test
    void refusesAMarkerShorterThanThirtyTwoCharacters() {

        var properties = validProperties();
        properties.put("axonia.support.intake-marker", "tooshort");

        assertValidationRejected(properties, "intakeMarker", "size must be between 32 and 2147483647");
    }
}
