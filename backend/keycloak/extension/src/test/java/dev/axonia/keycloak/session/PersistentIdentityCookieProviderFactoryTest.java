package dev.axonia.keycloak.session;

import org.junit.jupiter.api.Test;
import org.keycloak.Config;
import org.keycloak.cookie.CookieProvider;
import org.keycloak.cookie.CookieType;
import org.keycloak.models.KeycloakContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PersistentIdentityCookieProviderFactoryTest {

    private final PersistentIdentityCookieProviderFactory factory = new PersistentIdentityCookieProviderFactory();

    @Test
    void outranksKeycloaksDefaultProvider() {

        assertThat(factory.order()).isPositive();
    }

    @Test
    void isNamedForTheServerOption() {

        assertThat(factory.getId()).isEqualTo("axonia-identity-cookie");
    }

    @Test
    void readsACommaSeparatedRealmList() {

        assertThat(PersistentIdentityCookieProviderFactory.parseRealms(" axonia ,, axonia-dev "))
                .containsExactlyInAnyOrder("axonia", "axonia-dev");
    }

    @Test
    void appliesToNoRealmUntilOneIsNamed() {

        assertThat(PersistentIdentityCookieProviderFactory.parseRealms(null)).isEmpty();
    }

    @Test
    void decoratesKeycloaksOwnProviderForTheRealmsTheOptionNames() {

        var keycloakDefault = mock(CookieProvider.class);
        var session = sessionIn("axonia");
        var config = mock(Config.Scope.class);
        when(config.get("realms")).thenReturn("axonia");
        var configured = new PersistentIdentityCookieProviderFactory(ignored -> keycloakDefault);

        configured.init(config);
        configured.postInit(null);
        configured.create(session).set(CookieType.IDENTITY, "token", -1);
        configured.close();

        verify(keycloakDefault).set(CookieType.IDENTITY, "token", 31_536_000);
    }

    private static KeycloakSession sessionIn(String realmName) {

        var session = mock(KeycloakSession.class);
        var context = mock(KeycloakContext.class);
        var realm = mock(RealmModel.class);
        when(session.getContext()).thenReturn(context);
        when(context.getRealm()).thenReturn(realm);
        when(realm.getName()).thenReturn(realmName);
        when(realm.getSsoSessionMaxLifespan()).thenReturn(31_536_000);
        return session;
    }
}
