package dev.axonia.keycloak.linking;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SiblingAliasesTest {

    @Test
    void returnsTheOtherAliasesOfTheSameConnection() {

        var realm = providers(Map.of("acme-okta", "acme-okta", "acme-okta--acme-co-uk", "acme-okta"));

        assertThat(SiblingAliases.of("acme-okta--acme-co-uk", realm)).containsExactly("acme-okta");
    }

    @Test
    void neverReturnsTheArrivingAliasItself() {

        var realm = providers(Map.of("acme-okta", "acme-okta"));

        assertThat(SiblingAliases.of("acme-okta", realm)).isEmpty();
    }

    @Test
    void ignoresAliasesOfADifferentConnection() {

        var realm = providers(
                Map.of("acme-okta", "acme-okta", "acme-okta--acme-co-uk", "acme-okta", "zeta-entra", "zeta-entra"));

        assertThat(SiblingAliases.of("acme-okta", realm)).containsExactly("acme-okta--acme-co-uk");
    }

    @Test
    void anArrivingAliasWithNoConnectionMarkerHasNoSiblings() {

        var realm = providers(Map.of("acme-okta", "acme-okta"));

        assertThat(SiblingAliases.of("google", realm)).isEmpty();
    }

    @Test
    void aBlankConnectionMarkerIsNotAConnection() {

        var realm = providers(Map.of("google", "", "github", ""));

        assertThat(SiblingAliases.of("google", realm)).isEmpty();
    }

    @Test
    void theOrderIsStableSoTheProbeOrderIsPredictable() {

        var realm = new LinkedHashMap<String, String>();
        realm.put("acme-okta", "acme-okta");
        realm.put("acme-okta--b-example", "acme-okta");
        realm.put("acme-okta--c-example", "acme-okta");

        assertThat(SiblingAliases.of("acme-okta", realm)).containsExactly("acme-okta--b-example",
                "acme-okta--c-example");
    }

    @Test
    void theConfigKeyIsTheOneTheAdapterWrites() {

        assertThat(SiblingAliases.CONNECTION_CONFIG_KEY).isEqualTo("axonia.connection");
    }

    private static Map<String, String> providers(Map<String, String> connectionByAlias) {

        return new LinkedHashMap<>(connectionByAlias);
    }
}
