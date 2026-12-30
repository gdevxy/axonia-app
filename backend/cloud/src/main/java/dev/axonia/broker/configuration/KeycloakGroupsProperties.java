package dev.axonia.broker.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Keycloak Admin-API coordinates for the deployment's own realm: the base URL, the realm name, and the
 * client-credentials identity of the service account the admin client authenticates as, for every {@code Keycloak*}
 * adapter in this package.
 *
 * <table>
 * <tr>
 * <th>Property</th>
 * <th>Description</th>
 * <th>Dev default</th>
 * </tr>
 * <tr>
 * <td>{@code axonia.idp.keycloak.base-url}</td>
 * <td>Base URL of the Keycloak server (no trailing slash)</td>
 * <td>{@code http://localhost:8081}</td>
 * </tr>
 * <tr>
 * <td>{@code axonia.idp.keycloak.realm}</td>
 * <td>Realm name</td>
 * <td>{@code axonia-dev}</td>
 * </tr>
 * <tr>
 * <td>{@code axonia.idp.keycloak.client-id}</td>
 * <td>Client-credentials client id (env {@code AXONIA_IDP_KEYCLOAK_CLIENT_ID})</td>
 * <td>(defaults to {@code axonia-svc}; overridden per environment)</td>
 * </tr>
 * <tr>
 * <td>{@code axonia.idp.keycloak.client-secret}</td>
 * <td>Client-credentials client secret (env {@code AXONIA_IDP_KEYCLOAK_CLIENT_SECRET})</td>
 * <td>(empty - set via environment)</td>
 * </tr>
 * </table>
 *
 * <p>
 * Deployment prerequisite: the service account must hold the {@code realm-management} roles listed in
 * {@code backend/docs/dev/local_idp.md}.
 */
@ConfigurationProperties(prefix = "axonia.idp.keycloak")
public record KeycloakGroupsProperties(String baseUrl, String realm, String clientId, String clientSecret) {
}
