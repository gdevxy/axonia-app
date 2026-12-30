/**
 * The URL the customer's IdP must send the user back to. Keycloak brokers each
 * connection at its own endpoint, so this is per connection, never per realm.
 */
export function idpCallbackUrl(
  spEntityId: string,
  keycloakIdpAlias: string,
): string {
  return `${spEntityId}/broker/${keycloakIdpAlias}/endpoint`;
}
