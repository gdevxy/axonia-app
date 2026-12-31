package dev.axonia.broker.adapter.out.identity;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SocialLogin;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.identity.api.spi.SignInProviderResolver;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;

/**
 * Answers {@link SignInProviderResolver} from the alias Keycloak brokered the sign-in through: a social provider by its
 * name, an SSO connection by its display name.
 */
@Component
@RequiredArgsConstructor
class BrokerSignInProviderResolver implements SignInProviderResolver {

    private final SsoConnectionStore ssoConnectionRepository;
    private final SsoConnectionDomainStore ssoConnectionDomainRepository;

    @Override
    @Transactional(readOnly = true)
    public String resolve(String organizationId) {

        var alias = CurrentToken.claim("identity_provider");
        if (alias == null || alias.isBlank()) {
            return null;
        }
        return SocialLogin.ofAlias(alias).map(SocialLogin::getLabel).or(() -> connectionLabel(organizationId, alias))
                .orElse(null);
    }

    private Optional<String> connectionLabel(String organizationId, String alias) {

        return organizationId == null
                ? Optional.empty()
                : connectionFor(organizationId, alias).map(BrokerSignInProviderResolver::label);
    }

    /**
     * The token's {@code identity_provider} claim carries whichever alias the member actually signed in through, and
     * only a connection's own base alias is guaranteed to live on {@code sso_connection} - a second or later domain's
     * alias lives only in {@code sso_connection_domain}. The base alias is tried second rather than dropped, because a
     * DRAFT connection and one whose domains are all currently unproved still route on it alone.
     */
    private Optional<SsoConnectionRecord> connectionFor(String organizationId, String alias) {

        return ssoConnectionDomainRepository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, alias).flatMap(
                route -> ssoConnectionRepository.findByOrganizationIdAndId(organizationId, route.getSsoConnectionId()))
                .or(() -> ssoConnectionRepository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, alias));
    }

    private static String label(SsoConnectionRecord connection) {

        return connection.getProvider().federatesMicrosoftDirectory()
                ? connection.getDisplayName() + ", via Microsoft Entra ID"
                : connection.getDisplayName();
    }
}
