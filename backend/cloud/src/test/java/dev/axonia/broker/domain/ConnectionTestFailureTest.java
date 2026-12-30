package dev.axonia.broker.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectionTestFailureTest {

    @ParameterizedTest
    @CsvSource({"different_user_authenticated,SESSION_ALREADY_HELD",
            "DIFFERENT_USER_AUTHENTICATED,SESSION_ALREADY_HELD", "'  access_denied  ',ACCESS_DENIED"})
    void mapsTheErrorCodesItKnows(String reported, ConnectionTestFailure expected) {

        assertThat(ConnectionTestFailure.reportedAs(reported)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void readsNothingReportedAsNoTokenComingBack(String reported) {

        assertThat(ConnectionTestFailure.reportedAs(reported)).isEqualTo(ConnectionTestFailure.NO_TOKEN);
    }

    /**
     * The one that matters. An identity provider writes prose, and prose names people: this feature's headline error
     * quotes a username verbatim. Whatever arrives leaves as a code from this enum, so
     * {@code sso_connection.last_test_detail} stays the non-personal column ADR-0017 declares it to be - a cap on the
     * text would have stored the name and merely truncated it.
     */
    @Test
    void reducesAnIdentityProvidersOwnWordsToACodeThatNamesNobody() {

        var keycloak = "You are already authenticated as different user 'alice' in this session.";

        var failure = ConnectionTestFailure.reportedAs(keycloak);

        assertThat(failure).isEqualTo(ConnectionTestFailure.PROVIDER_ERROR);
        assertThat(failure.name()).doesNotContain("alice");
    }

    @Test
    void namesAFailureByItsCode() {

        assertThat(ConnectionTestFailure.nameOf(ConnectionTestFailure.ACCESS_DENIED)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void namesNoFailureAsNothing() {

        assertThat(ConnectionTestFailure.nameOf(null)).isNull();
    }
}
