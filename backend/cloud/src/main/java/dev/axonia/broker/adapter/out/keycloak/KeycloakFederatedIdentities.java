package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;

/**
 * Keycloak-backed {@link MemberIdentityLinks}: which identity providers a member has arrived through, and the removal
 * of one.
 *
 * <p>
 * An adapter of its own rather than two more methods on {@link KeycloakIdentityBrokerAdapter}. That class provisions
 * identity providers; this reads and writes the links between a <em>person</em> and one, which is a different resource,
 * a different admin API route and a different reason to be called - the succession record and its reversal, rather than
 * any connection write. Keeping them apart is also what lets the succession recorder and the undo hold a port that
 * cannot delete a customer's connection.
 *
 * <p>
 * <strong>The grant already covers both routes; no new {@code realm-management} role is needed.</strong> Measured
 * against the running realm on 2026-09-10: {@code GET /users/{id}/federated-identity} answers 200 and {@code DELETE
 * /users/{id}/federated-identity/{alias}} answers 204 for this service account. {@code view-users} is composite and
 * brings {@code query-users} with it, and {@code manage-users} covers the delete. Roadmap 0072 narrowed this service
 * account from {@code manage-realm} down to seven named roles deliberately, so nothing here should widen it back.
 */
@Component
class KeycloakFederatedIdentities implements MemberIdentityLinks {

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LINKS = new ParameterizedTypeReference<>() {
    };

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakFederatedIdentities(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    /**
     * The aliases {@code subject} is federated on, in whatever order Keycloak answers.
     *
     * <p>
     * A link carrying no {@code identityProvider} names no alias and is dropped rather than becoming a null in the set
     * the caller compares against.
     */
    @Override
    public List<String> federatedIdentitiesOf(String subject) {
        return linksOf(subject).stream().map(MemberLink::alias).toList();
    }

    @Override
    public List<MemberLink> linksOf(String subject) {

        var links = restClient.get().uri("/admin/realms/{realm}/users/{id}/federated-identity", props.realm(), subject)
                .retrieve().body(LINKS);
        if (links == null) {
            throw new RestClientException("Keycloak answered no list of federated identities");
        }
        return links.stream().filter(link -> link.get("identityProvider") instanceof String)
                .map(link -> new MemberLink((String) link.get("identityProvider"), (String) link.get("userName")))
                .toList();
    }

    /**
     * Breaks one link, leaving the account itself untouched. An alias the member is not linked on is already in the
     * state the caller asked for, which is {@link KeycloakDeletion}'s whole subject.
     */
    @Override
    public void unlink(String subject, String alias) {

        KeycloakDeletion.whereAbsenceIsSuccess(restClient.delete()
                .uri("/admin/realms/{realm}/users/{id}/federated-identity/{alias}", props.realm(), subject, alias),
                "federated-identity/" + alias + " of " + subject);
    }
}
