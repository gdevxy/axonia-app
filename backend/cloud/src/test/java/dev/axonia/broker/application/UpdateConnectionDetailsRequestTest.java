package dev.axonia.broker.application;

import jakarta.validation.Validation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UpdateConnectionDetailsRequestTest {

    /** The copy the record takes must not turn a missing list into a server error. */
    @Test
    void missingDomainsAreAValidationErrorRatherThanAFailure() {

        // given
        var sut = new UpdateConnectionDetailsRequest("Acme", null);

        // when
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var actual = factory.getValidator().validate(sut);

            // then
            assertThat(actual).extracting(violation -> violation.getPropertyPath().toString()).contains("emailDomains");
        }
    }
}
