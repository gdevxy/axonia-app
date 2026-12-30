package dev.axonia.keycloak.session;

import java.util.Arrays;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.keycloak.Config;
import org.keycloak.cookie.CookieProvider;
import org.keycloak.cookie.CookieProviderFactory;
import org.keycloak.cookie.DefaultCookieProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;

/**
 * Registers {@link PersistentIdentityCookieProvider} as the server's cookie provider. A positive {@link #order()} is
 * what makes Keycloak prefer it over its built-in {@code default} without any server option naming it.
 *
 * <p>
 * The realms it applies to are listed in the {@code realms} option, so every realm left out, {@code master} above all,
 * keeps Keycloak's browser-session identity cookie unchanged.
 */
public class PersistentIdentityCookieProviderFactory implements CookieProviderFactory {

    /** Names the option {@code KC_SPI_COOKIE__AXONIA_IDENTITY_COOKIE__REALMS}. */
    public static final String PROVIDER_ID = "axonia-identity-cookie";

    private final Function<KeycloakSession, CookieProvider> keycloakDefault;
    private Set<String> realms = Set.of();

    public PersistentIdentityCookieProviderFactory() {
        this(DefaultCookieProvider::new);
    }

    PersistentIdentityCookieProviderFactory(Function<KeycloakSession, CookieProvider> keycloakDefault) {
        this.keycloakDefault = keycloakDefault;
    }

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public int order() {
        return 1;
    }

    @Override
    public CookieProvider create(KeycloakSession session) {
        return new PersistentIdentityCookieProvider(keycloakDefault.apply(session), session, realms);
    }

    @Override
    public void init(Config.Scope config) {
        realms = parseRealms(config.get("realms"));
    }

    static Set<String> parseRealms(String declared) {

        if (declared == null) {
            return Set.of();
        }
        return Arrays.stream(declared.split(",")).map(String::strip).filter(name -> !name.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
        // Nothing to warm.
    }

    @Override
    public void close() {
        // No resources held.
    }
}
