package dev.axonia.broker.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EntraFederationMetadataUrlTest {

    private static final String DIRECTORY_ID = "a1b2c3d4-0000-4000-8000-0123456789ab";
    private static final String APPLICATION_ID = "d4c3b2a1-0000-4000-8000-ba9876543210";

    @Test
    void buildsTheAppScopedDocumentsAddress() {

        assertThat(EntraFederationMetadataUrl.of(DIRECTORY_ID, APPLICATION_ID))
                .isEqualTo("https://login.microsoftonline.com/" + DIRECTORY_ID
                        + "/federationmetadata/2007-06/federationmetadata.xml?appid=" + APPLICATION_ID);
    }

    /**
     * The point of the class. The two values reach a URL axonia hands to Keycloak, and Keycloak fetches it from inside
     * the private network, so a value that can leave its path segment is the whole SSRF surface this design closed by
     * deriving.
     */
    @Test
    void refusesADirectoryThatCouldEscapeThePath() {

        assertThatThrownBy(() -> EntraFederationMetadataUrl.of("tenant/../..", APPLICATION_ID))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * {@code applicationId} lands unencoded in the query string rather than the path, but it is refused by the same
     * check for the same reason: a value carrying {@code #} or whitespace there would change the URL Keycloak fetches
     * just as one escaping a path segment would.
     */
    @Test
    void refusesAnApplicationIdThatCouldEscapeTheQuery() {

        assertThatThrownBy(() -> EntraFederationMetadataUrl.of(DIRECTORY_ID, "app/../.."))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesANullDirectoryId() {

        assertThatThrownBy(() -> EntraFederationMetadataUrl.of(null, APPLICATION_ID))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
