package dev.axonia.broker.adapter.out.keycloak;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.OrganizationDomain;
import dev.axonia.shared.api.error.ConflictException;

/**
 * Keycloak Admin-API adapter for self-serve hub Organizations. The KC org ALIAS is the axonia organization id - the
 * organization-membership mapper emits the alias as the {@code org} claim, so alias == RLS key. The KC org NAME is
 * built from that id ({@link KeycloakOrganizations#nameOf}), and the name people gave is only its description, for
 * whoever reads the admin console. Every hub gets a synthetic {@code <alias>.hub.invalid} domain: KC organizations
 * require one, and .invalid (RFC 2606) guarantees it never routes a real email login.
 */
@Component
class KeycloakHubOrganizationsAdapter implements IdentityOrganizations {

    private static final String MEMBER_PATH = "/admin/realms/{realm}/organizations/{organizationId}/members/{userId}";

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakHubOrganizationsAdapter(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    @Override
    public String ensureHubOrganization(String alias, String displayName) {
        return findByAlias(alias).map(org -> (String) org.get("id"))
                .orElseGet(() -> createOrganization(alias, displayName));
    }

    @Override
    public void renameHubOrganization(String alias, String displayName) {
        var organization = findByAlias(alias).orElseThrow(
                () -> new IllegalStateException("No Keycloak organization with alias '" + alias + "' to rename"));
        var body = new HashMap<>(organization);
        body.put("name", KeycloakOrganizations.nameOf(alias));
        body.put("description", displayName);
        restClient.put().uri("/admin/realms/{realm}/organizations/{orgId}", props.realm(), organization.get("id"))
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
    }

    /** Exact alias lookup; see {@link KeycloakOrganizations#findByAlias} for why {@code ?search=} cannot be used. */
    private Optional<Map<String, Object>> findByAlias(String alias) {
        return KeycloakOrganizations.findByAlias(restClient, props.realm(), alias);
    }

    @Override
    public String createFreshHubOrganization(String alias, String displayName) {
        findByAlias(alias).ifPresent(stale -> deleteOrganization((String) stale.get("id"), alias));
        return createOrganization(alias, displayName);
    }

    @Override
    public void deleteHubOrganization(String alias) {
        findByAlias(alias).ifPresent(org -> deleteOrganization((String) org.get("id"), alias));
    }

    private void deleteOrganization(String organizationId, String alias) {
        restClient.delete().uri("/admin/realms/{realm}/organizations/{id}", props.realm(), organizationId)
                .<Void>exchange((req, res) -> {
                    var status = res.getStatusCode();
                    if (status.is2xxSuccessful() || status == HttpStatus.NOT_FOUND) {
                        // 2xx = deleted; 404 = already absent - both are success per the port contract.
                        return null;
                    }
                    throw new RestClientException("DELETE organizations/" + alias + " failed: " + status);
                });
    }

    @Override
    public void addMember(String keycloakOrganizationId, String userSubject) {
        try {
            restClient.post()
                    .uri("/admin/realms/{realm}/organizations/{orgId}/members", props.realm(), keycloakOrganizationId)
                    .contentType(MediaType.APPLICATION_JSON).body("\"" + userSubject + "\"").retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.Conflict alreadyMember) {
            // Join is idempotent: the user is already a member - the desired end state holds.
        } catch (HttpClientErrorException.BadRequest | HttpClientErrorException.NotFound refused) {
            if (isAccountGone(userSubject)) {
                throw new ConflictException("account_gone", "This account no longer exists.");
            }
            throw refused;
        }
    }

    @Override
    public boolean isAccountGone(String userSubject) {
        return !isThere(restClient.get().uri("/admin/realms/{realm}/users/{userId}", props.realm(), userSubject),
                "GET user");
    }

    @Override
    public List<String> memberSubjects(String alias) {
        return findByAlias(alias).map(org -> (String) org.get("id"))
                .map(new KeycloakOrganizationMembers(restClient, props.realm())::all).orElse(List.of()).stream()
                .map(member -> (String) member.get("id")).toList();
    }

    @Override
    public void removeMember(String alias, String userSubject) {
        findByAlias(alias).map(org -> (String) org.get("id")).filter(id -> becomesUnmanaged(id, userSubject))
                .ifPresent(id -> deleteMember(id, userSubject));
    }

    /**
     * False when the person is no member. Keycloak deletes the whole account of a managed member it removes. A Keycloak
     * without this route answers 404 too, so a 404 counts only once the member is confirmed to be absent.
     */
    private boolean becomesUnmanaged(String organizationId, String userSubject) {
        var unmanaged = isThere(
                restClient.put().uri(MEMBER_PATH + "/membership-type", props.realm(), organizationId, userSubject)
                        .contentType(MediaType.APPLICATION_JSON).body("\"UNMANAGED\""),
                "PUT membership-type of a member of organization " + organizationId);
        if (!unmanaged && isThere(restClient.get().uri(MEMBER_PATH, props.realm(), organizationId, userSubject),
                "GET member of organization " + organizationId)) {
            throw new RestClientException("Keycloak cannot turn a member of organization " + organizationId
                    + " unmanaged, so removing them could delete their account");
        }
        return unmanaged;
    }

    private void deleteMember(String organizationId, String userSubject) {
        isThere(restClient.delete().uri(MEMBER_PATH, props.realm(), organizationId, userSubject),
                "DELETE member of organization " + organizationId);
    }

    /** False on a 404: whatever the call addressed is already gone. */
    private static boolean isThere(RestClient.RequestHeadersSpec<?> request, String description) {
        return request.exchange((req, res) -> {
            var status = res.getStatusCode();
            if (status.is2xxSuccessful()) {
                return true;
            }
            if (status == HttpStatus.NOT_FOUND) {
                return false;
            }
            throw new RestClientException(description + " failed: " + status);
        });
    }

    private String createOrganization(String alias, String displayName) {
        var body = Map.of("name", KeycloakOrganizations.nameOf(alias), "description", displayName, "alias", alias,
                "domains", List.of(Map.of("name", OrganizationDomain.placeholderOf(alias).name())));
        var response = restClient.post().uri("/admin/realms/{realm}/organizations", props.realm())
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
        var location = response.getHeaders().getLocation();
        if (location == null) {
            throw new IllegalStateException("Keycloak did not return a Location for the new organization: " + alias);
        }
        var path = location.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
