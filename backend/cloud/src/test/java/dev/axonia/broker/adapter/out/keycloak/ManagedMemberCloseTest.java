package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What is left of a company that had a login: its provider, and the people who arrived through it as managed members,
 * whose accounts Keycloak deletes along with the Organization.
 */
@Tag("integration")
class ManagedMemberCloseTest extends ManagedMemberDrive {

    private static final String USERS = "/admin/realms/" + PLATFORM + "/users/";
    private static final String PROVIDERS = "/admin/realms/" + PLATFORM + "/identity-provider/instances/";
    private static final String ORGANIZATIONS = "/admin/realms/" + PLATFORM + "/organizations";

    private final KeycloakClosingOrganizations sut = new KeycloakClosingOrganizations(SERVICE_ACCOUNT, PROPS);
    private final KeycloakHubOrganizationsAdapter organizations = new KeycloakHubOrganizationsAdapter(SERVICE_ACCOUNT,
            PROPS);

    @Test
    void closingKeepsAManagedMemberWhoOwnsTheirAccount() throws Exception {

        // given
        var owned = signIn(newColleague());
        var other = signIn(newColleague());
        setPassword(owned);
        var otherProvider = providerOfAnotherOrganization();
        assertThat(sut.managedMembersOf(COMPANY)).containsExactlyInAnyOrder(owned, other);
        assertThat(membershipType(owned)).isEqualTo("MANAGED");

        // when
        sut.removeConnections(COMPANY);

        // then
        assertThat(status(PROVIDERS + PROVIDER)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status(PROVIDERS + otherProvider)).isEqualTo(HttpStatus.OK);
        assertThat(new KeycloakFederatedIdentities(SERVICE_ACCOUNT, PROPS).federatedIdentitiesOf(other)).isEmpty();
        assertThat(sut.managedMembersOf(COMPANY)).containsExactlyInAnyOrder(owned, other);

        // when
        organizations.removeMember(COMPANY, owned);

        // then
        assertThat(sut.managedMembersOf(COMPANY)).containsExactly(other);

        // when
        organizations.deleteHubOrganization(COMPANY);

        // then
        assertThat(status(ORGANIZATIONS + "/" + companyId)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status(USERS + owned)).isEqualTo(HttpStatus.OK);
        assertThat(status(USERS + other)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(sut.managedMembersOf(COMPANY)).isEmpty();
        sut.removeConnections(COMPANY);
    }

    private static String providerOfAnotherOrganization() {

        var alias = "close-other-" + UUID.randomUUID();
        create("/admin/realms/" + PLATFORM + "/identity-provider/instances",
                Map.of("alias", alias, "providerId", "oidc", "enabled", true, "config",
                        Map.of(KeycloakIdentityBrokerAdapter.CONNECTION_KEY, alias, "clientId", "close", "clientSecret",
                                "close", "authorizationUrl", "https://login.example/auth", "tokenUrl",
                                "https://login.example/token")));
        var other = idOf(create(ORGANIZATIONS,
                Map.of("name", alias, "alias", alias, "domains", List.of(Map.of("name", alias + ".example")))));
        new KeycloakOrganizations(SERVICE_ACCOUNT, PROPS).linkIdentityProvider(other, alias);
        return alias;
    }

    private static void setPassword(String subject) {
        admin().put().uri(USERS + subject + "/reset-password").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "password", "value", "a-password", "temporary", false)).retrieve()
                .toBodilessEntity();
    }
}
