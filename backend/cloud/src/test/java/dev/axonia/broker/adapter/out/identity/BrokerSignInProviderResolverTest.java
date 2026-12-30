package dev.axonia.broker.adapter.out.identity;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecordMother;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@MockitoSettings
class BrokerSignInProviderResolverTest {

    private static final Long CONNECTION_ID = 42L;

    @Mock
    private SsoConnectionStore ssoConnectionRepository;

    @Mock
    private SsoConnectionDomainStore ssoConnectionDomainRepository;

    private BrokerSignInProviderResolver resolver;

    @AfterEach
    void clearContext() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void aSocialAliasIsNamedDirectly() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        withClaim("google");

        assertThat(resolver.resolve("acme")).isEqualTo("Google");
    }

    @Test
    void aSocialAliasIsCaseInsensitive() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        withClaim("GitHub");

        assertThat(resolver.resolve("acme")).isEqualTo("GitHub");
    }

    @Test
    void anEnterpriseAliasReadsItsConnection() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        withClaim("acme-sso");
        when(ssoConnectionRepository.findByOrganizationIdAndKeycloakIdpAlias("acme", "acme-sso"))
                .thenReturn(Optional.of(SsoConnectionRecordMother.entra().displayName("Acme SSO").build()));

        assertThat(resolver.resolve("acme")).isEqualTo("Acme SSO, via Microsoft Entra ID");
    }

    @Test
    void anEnterpriseAliasOnANonEntraConnectionOmitsTheViaSuffix() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        withClaim("acme-sso");
        when(ssoConnectionRepository.findByOrganizationIdAndKeycloakIdpAlias("acme", "acme-sso"))
                .thenReturn(Optional.of(SsoConnectionRecordMother.any().displayName("Acme SSO").build()));

        assertThat(resolver.resolve("acme")).isEqualTo("Acme SSO");
    }

    @Test
    void anAliasWithNoConnectionIsNotGuessedAt() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        withClaim("vanished");
        when(ssoConnectionRepository.findByOrganizationIdAndKeycloakIdpAlias("acme", "vanished"))
                .thenReturn(Optional.empty());

        assertThat(resolver.resolve("acme")).isNull();
    }

    @Test
    void anEnterpriseAliasWithNoOrganizationIsNotLookedUp() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        withClaim("acme-sso");

        assertThat(resolver.resolve(null)).isNull();
    }

    /**
     * A personal access token carries no OIDC claims at all. The chip is absent in that case, never an "Unknown"
     * provider somebody would read as a defect.
     */
    @Test
    void anAbsentClaimResolvesToNothing() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        authenticateWithoutClaim();

        assertThat(resolver.resolve("acme")).isNull();
    }

    @Test
    void aBlankClaimResolvesToNothing() {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        withClaim("   ");

        assertThat(resolver.resolve("acme")).isNull();
    }

    @Test
    void resolve_namesTheConnectionWhenTheMemberArrivedOnItsSecondDomainsAlias() {

        givenConnection("org1", "Acme", "org1-acme", List.of("org1-acme", "org1-acme-acme-co-uk"));
        givenTokenIdentityProvider("org1-acme-acme-co-uk");

        assertThat(resolver.resolve("org1")).isEqualTo("Acme");
    }

    @Test
    void resolve_stillNamesTheConnectionThroughItsBaseAlias() {

        givenConnection("org1", "Acme", "org1-acme", List.of("org1-acme", "org1-acme-acme-co-uk"));
        givenTokenIdentityProvider("org1-acme");

        assertThat(resolver.resolve("org1")).isEqualTo("Acme");
    }

    /**
     * Stubs every alias the connection could be reached through - its base alias and every other alias it routes -
     * since each test then resolves through only one of them, leaving the rest genuinely unreachable stubs.
     */
    private void givenConnection(String organizationId, String displayName, String baseAlias, List<String> aliases) {

        resolver = new BrokerSignInProviderResolver(ssoConnectionRepository, ssoConnectionDomainRepository);
        var connection = SsoConnectionRecordMother.any().organizationId(organizationId).displayName(displayName)
                .keycloakIdpAlias(baseAlias).id(CONNECTION_ID).build();
        lenient().when(ssoConnectionRepository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, baseAlias))
                .thenReturn(Optional.of(connection));
        lenient().when(ssoConnectionRepository.findByOrganizationIdAndId(organizationId, CONNECTION_ID))
                .thenReturn(Optional.of(connection));
        aliases.stream().filter(alias -> !alias.equals(baseAlias)).forEach(alias -> lenient()
                .when(ssoConnectionDomainRepository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, alias))
                .thenReturn(Optional.of(SsoConnectionDomainRecord.builder().ssoConnectionId(CONNECTION_ID)
                        .organizationId(organizationId).domain("acme.co.uk").keycloakIdpAlias(alias).build())));
    }

    private static void givenTokenIdentityProvider(String alias) {

        withClaim(alias);
    }

    private static void withClaim(String value) {

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("token")
                .header("alg", "none").subject("sub-1").claim("identity_provider", value).build()));
    }

    private static void authenticateWithoutClaim() {

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("token").header("alg", "none").subject("sub-1").claim("org", "acme").build()));
    }
}
