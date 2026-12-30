package dev.axonia.keycloak.session;

import java.util.Set;

import jakarta.ws.rs.core.NewCookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.cookie.CookieProvider;
import org.keycloak.cookie.CookieType;
import org.keycloak.models.KeycloakContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PersistentIdentityCookieProviderTest {

    private static final int YEAR = 31_536_000;
    private static final int BROWSER_SESSION = NewCookie.DEFAULT_MAX_AGE;

    private final CookieProvider delegate = mock(CookieProvider.class);
    private final KeycloakSession session = mock(KeycloakSession.class);
    private final KeycloakContext context = mock(KeycloakContext.class);
    private final RealmModel realm = mock(RealmModel.class);

    private final PersistentIdentityCookieProvider cookies = new PersistentIdentityCookieProvider(delegate, session,
            Set.of("axonia"));

    @BeforeEach
    void wireTheRealm() {

        when(session.getContext()).thenReturn(context);
        when(context.getRealm()).thenReturn(realm);
        when(realm.getName()).thenReturn("axonia");
        when(realm.getSsoSessionMaxLifespan()).thenReturn(YEAR);
    }

    @Test
    void givesTheIdentityCookieTheRealmsSessionLifespan() {

        cookies.set(CookieType.IDENTITY, "token", BROWSER_SESSION);

        verify(delegate).set(CookieType.IDENTITY, "token", YEAR);
    }

    @Test
    void keepsALifetimeKeycloakAlreadyChose() {

        cookies.set(CookieType.IDENTITY, "token", 600);

        verify(delegate).set(CookieType.IDENTITY, "token", 600);
    }

    @Test
    void leavesEveryOtherBrowserSessionCookieAlone() {

        cookies.set(CookieType.AUTH_SESSION_ID, "id", BROWSER_SESSION);

        verify(delegate).set(CookieType.AUTH_SESSION_ID, "id", BROWSER_SESSION);
    }

    @Test
    void leavesARealmThatDidNotAskAlone() {

        when(realm.getName()).thenReturn("master");

        cookies.set(CookieType.IDENTITY, "token", BROWSER_SESSION);

        verify(delegate).set(CookieType.IDENTITY, "token", BROWSER_SESSION);
    }

    @Test
    void leavesARealmWithNoSessionCeilingAlone() {

        when(realm.getSsoSessionMaxLifespan()).thenReturn(0);

        cookies.set(CookieType.IDENTITY, "token", BROWSER_SESSION);

        verify(delegate).set(CookieType.IDENTITY, "token", BROWSER_SESSION);
    }

    @Test
    void leavesARequestWithNoRealmAlone() {

        when(context.getRealm()).thenReturn(null);

        cookies.set(CookieType.IDENTITY, "token", BROWSER_SESSION);

        verify(delegate).set(CookieType.IDENTITY, "token", BROWSER_SESSION);
    }

    @Test
    void passesEverythingElseThrough() {

        when(delegate.get(CookieType.IDENTITY)).thenReturn("token");

        cookies.set(CookieType.LOCALE, "en");
        cookies.expire(CookieType.IDENTITY);
        cookies.close();

        verify(delegate).set(CookieType.LOCALE, "en");
        verify(delegate).expire(CookieType.IDENTITY);
        verify(delegate).close();
        assertThat(cookies.get(CookieType.IDENTITY)).isEqualTo("token");
    }
}
