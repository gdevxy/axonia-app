package dev.axonia.keycloak.session;

import java.util.Set;

import jakarta.ws.rs.core.NewCookie;

import org.keycloak.cookie.CookieProvider;
import org.keycloak.cookie.CookieType;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;

/**
 * Keycloak's own cookie handling, except that {@code KEYCLOAK_IDENTITY} outlives the browser in the realms that ask for
 * it.
 *
 * <p>
 * Keycloak gives that cookie a lifetime only to a remember-me session and otherwise leaves it a browser-session cookie,
 * deleted on quit. The app's own session survives a quit for sixty days, so after a restart a member is still signed in
 * to axonia but no longer to Keycloak, and the one thing that must pass back through Keycloak, entering another
 * organization, lands on a login form. Remember-me cannot carry it: both the username and the password step clear it
 * unless a checkbox is ticked, and a brokered login never passes through either.
 *
 * <p>
 * The cookie is given the realm's session lifespan, the same ceiling Keycloak already stamps into the token it holds
 * and onto {@code KEYCLOAK_SESSION}. Whether the session behind it is still alive stays Keycloak's server-side
 * decision; this only stops a browser restart from throwing a live session away.
 */
public class PersistentIdentityCookieProvider implements CookieProvider {

    private final CookieProvider delegate;
    private final KeycloakSession session;
    private final Set<String> realms;

    public PersistentIdentityCookieProvider(CookieProvider delegate, KeycloakSession session, Set<String> realms) {
        this.delegate = delegate;
        this.session = session;
        this.realms = Set.copyOf(realms);
    }

    @Override
    public void set(CookieType cookieType, String value) {
        delegate.set(cookieType, value);
    }

    @Override
    public void set(CookieType cookieType, String value, int maxAge) {
        delegate.set(cookieType, value, lifetime(cookieType, maxAge));
    }

    @Override
    public String get(CookieType cookieType) {
        return delegate.get(cookieType);
    }

    @Override
    public void expire(CookieType cookieType) {
        delegate.expire(cookieType);
    }

    @Override
    public void close() {
        delegate.close();
    }

    private int lifetime(CookieType cookieType, int maxAge) {

        if (!isBrowserSessionIdentityCookie(cookieType, maxAge)) {
            return maxAge;
        }
        RealmModel realm = session.getContext().getRealm();
        if (realm == null || !realms.contains(realm.getName()) || realm.getSsoSessionMaxLifespan() <= 0) {
            return maxAge;
        }
        return realm.getSsoSessionMaxLifespan();
    }

    private static boolean isBrowserSessionIdentityCookie(CookieType cookieType, int maxAge) {
        return CookieType.IDENTITY.getName().equals(cookieType.getName()) && maxAge == NewCookie.DEFAULT_MAX_AGE;
    }
}
