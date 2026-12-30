import { z } from "zod";

import {
  connectionRouteSchema,
  connectionTestOutcomeSchema,
} from "@/cloud/features/sso/domain/connection-route";
import { connectionSuccessionSchema } from "@/cloud/features/sso/domain/connection-succession";

export const idpProviderSchema = z.enum([
  "ENTRA",
  "OKTA",
  "GOOGLE",
  "GENERIC_OIDC",
  "GENERIC_SAML",
]);

export const ssoConnectionSchema = z.object({
  id: z.number(),
  organizationId: z.string(),
  protocol: z.enum(["SAML", "OIDC"]),
  displayName: z.string(),
  status: z.enum(["DRAFT", "ENABLED", "DISABLED"]),
  emailDomains: z.array(z.string()),
  keycloakIdpAlias: z.string(),
  provider: idpProviderSchema,
  aadTenantId: z.string().nullable(),
  health: z.enum(["HEALTHY", "UNHEALTHY", "UNKNOWN"]),
  healthDetail: z.string().nullable(),
  healthCheckedAt: z.string().nullable(),
  graphConsent: z
    .enum(["GRANTED", "INCOMPLETE", "ABSENT", "UNKNOWN"])
    .nullable(),
  graphConsentDetail: z.string().nullable(),
  graphConsentCheckedAt: z.string().nullable(),
  graphConsentUrl: z.string().nullable(),
  /**
   * When somebody Microsoft authenticated at `aadTenantId` signed in through this connection, and null until that has
   * happened. Microsoft Graph is not read at all while it is null, so it, not `graphConsent`, is what decides whether
   * group discovery and avatar sync are on. The reason it is null differs by protocol, which is why the console reads
   * `protocol` beside it.
   */
  tenantProvedAt: z.string().nullable(),
  /**
   * The domains this connection is actually routing sign-in for right now, a subset of `emailDomains`.
   *
   * Deliberately not defaulted, unlike most optional-looking fields: the backend and the worker deploy
   * separately, and a default would answer an absent field with "this connection routes nobody", on every
   * domain at once. An administrator acting on that reads it as a broken connection and fixes it by deleting
   * and recreating one, which unlinks every member. A refused parse instead reaches the list's own error
   * state, which says the connections could not be read and asks for nothing.
   */
  routedDomains: z.array(z.string()),
  /** One route per name in `routedDomains`. Not defaulted, for the reason `routedDomains` isn't. */
  routes: z.array(connectionRouteSchema),
  /**
   * The headline: derived backend-side from `status`, `lastTestOutcome` and `routedDomains` -
   * the facts axonia actually checked - rather than read off `health`, which only compares
   * Keycloak's configuration against the spec and never contacts the provider.
   *
   * Deliberately not defaulted, for the same reason as `routedDomains`: a default would answer
   * an absent field with a confident wrong state on every connection at once. A refused parse
   * reaches the list's error state instead.
   */
  readiness: z.enum([
    "DISABLED",
    "NOT_REACHABLE",
    "REACHABLE_ROUTING_NOBODY",
    "LIVE",
  ]),
  lastTestOutcome: connectionTestOutcomeSchema,
  /**
   * A bounded `ConnectionTestFailure` reason code, never the identity provider's own words:
   * `sso_connection.last_test_detail` is declared non-personal under ADR-0017. Deliberately a
   * plain string rather than a zod enum, unlike `readiness` above - a code added to the backend
   * later degrades to a generic sentence instead of refusing to parse the whole list.
   */
  lastTestDetail: z.string().nullable(),
  lastTestAt: z.string().nullable(),
  /**
   * What the last issuer check found. Deliberately a boxed boolean with no
   * default: null is "never checked", false is "checked, and nothing usable
   * answered" - collapsing the two would make a provider that is merely down
   * indistinguishable from one nobody has asked about yet.
   */
  issuerReachable: z.boolean().nullable(),
  issuerCheckedAt: z.string().nullable(),
  /**
   * Not uniformly a check. For SAML it is one: the customer's IdP metadata
   * came back and parsed.
   *
   * For OIDC it has two grounds of different weight. Before a test has run it
   * is an administrator's recorded assertion that axonia's callback URL was
   * registered at their identity provider, which is a claim no request from
   * here can observe. Once a sign-in test has passed it rests on the sign-in
   * itself, because a provider refuses an unregistered redirect URI before
   * issuing anything. Which ground carries it is read off `lastTestOutcome`;
   * see `ConnectStep.groundOf`, and `ConnectionHandover` for the rule.
   */
  callbackHandedOver: z.boolean(),
  /** Where the provider publishes its metadata, and null for a connection resting on a pasted document. */
  samlMetadataUrl: z.string().nullable(),
  /**
   * Whether that URL still answers. Null is "never asked", false is "asked, and nothing usable
   * answered" - the same distinction `issuerReachable` carries, and for the same reason.
   *
   * Deliberately not defaulted, for the same reason as `routedDomains` and `readiness`: the
   * backend and the worker deploy separately, and a default would answer an absent field with a
   * confident wrong state on every connection at once.
   */
  metadataReachable: z.boolean().nullable(),
  /** When that URL last served usable metadata, and null while it never has. */
  metadataConfirmedAt: z.string().nullable(),
  /**
   * When it was last asked, whatever the answer was, and null on a row nothing has ever asked.
   *
   * The only stamp a connection whose address has never answered has, which is the ordinary state
   * of a SAML draft set up before sign-on was finished at the provider. Without it the Connect
   * step's re-check has nothing to move: `metadataConfirmedAt` stays null and `metadataReachable`
   * stays false, so the control would read as though it had done nothing.
   */
  metadataCheckedAt: z.string().nullable(),
  /**
   * The identifier of axonia's registration at the provider, and not a secret.
   *
   * One column, two protocols. On OIDC it is the client id, which rides in every authorization URL
   * and sits on the provider's own overview blade. On Entra over SAML it is the same app
   * registration's application id, which is half of the metadata address axonia derives - so a
   * caller reading this as "the OIDC client id" on a SAML row is reading the wrong thing. The
   * credentials fieldset is OIDC-gated, which is the only reason that has not bitten yet.
   *
   * Null on a connection written before it was persisted, which is not the same fact as a
   * connection having no client, so nothing here may read a null as "no credential".
   */
  providerClientId: z.string().nullable(),
  /**
   * What axonia was told about the secret expiring, never anything it observed. `UNKNOWN` is a real
   * answer rather than a missing one, and it is reachable both by a row written before the choice
   * existed and by any write that replaces the secret without restating it.
   *
   * Deliberately not defaulted, matching `readiness` and `routedDomains`: the backend and the worker
   * deploy separately, and a default would answer an absent field with a confident wrong state on
   * every connection at once. A refused parse reaches the list's error state instead.
   *
   * That makes the deploy order load-bearing, which is the price of the paragraph above and is
   * stated here because nothing else states it: a console shipped ahead of the backend that serves
   * this field refuses every connection at once and drops the whole SSO page to its error state, not
   * only the credential panel. A wrong state on every connection is the worse of the two, but the
   * cheaper of the two is a backend deployed first.
   */
  oidcSecretExpiry: z.enum(["DATED", "NEVER_EXPIRES", "UNKNOWN"]),
  /** When the secret stops working, and non-null only alongside `DATED`, which the database enforces. */
  oidcSecretExpiresAt: z.string().nullable(),
  /**
   * Which keys Keycloak validates a SAML connection's assertions against, recorded by the save that handed the
   * configuration over, and null for OIDC and for a DRAFT. Not derivable from `metadataConfirmedAt`: the sweep moves
   * that without touching Keycloak. Read beside `tenantProvedAt` to say whether a SAML sign-in can ever confirm the
   * directory, because only `DESCRIPTOR_URL` is Microsoft's word rather than the administrator's.
   */
  samlTrustRoot: z.enum(["DESCRIPTOR_URL", "PASTED_CERTIFICATE"]).nullable(),
  /**
   * The window a customer opened declaring that people arriving here used to arrive through another
   * of their connections, and null on the great majority of connections, which never needed one.
   *
   * It stays non-null after the window shuts: a closed succession is still something the Continuity
   * section has to be able to say happened, and the members it matched go on being listed under it.
   *
   * Deliberately not defaulted, for the same reason as `routedDomains` and `readiness`: a default
   * would answer an absent field with "this connection never declared one" on every connection at
   * once, which is the one thing an administrator mid-migration must not be told. A refused parse
   * reaches the list's own error state instead.
   */
  succession: connectionSuccessionSchema.nullable(),
});

export type SsoConnection = z.infer<typeof ssoConnectionSchema>;
export type SsoProtocol = SsoConnection["protocol"];
export type IdpProvider = SsoConnection["provider"];

/**
 * Whether this vendor federates a Microsoft directory, and so has a directory ID, a Graph consent
 * and a derived issuer to reason about. Mirrors the backend's `IdpProvider.federatesMicrosoftDirectory`.
 *
 * Named after the capability rather than written as `provider === "ENTRA"` at each site, because
 * `IdpProvider` names five vendors and the next one Microsoft ships would otherwise have to be
 * found by grep in every branch that meant this and happened to say Entra.
 */
export function federatesMicrosoftDirectory(provider: IdpProvider): boolean {
  return provider === "ENTRA";
}

/**
 * Whether the keys this connection's sign-ins are validated against are Microsoft's, and so whether a sign-in through
 * it can prove the directory it names. Mirrors the backend's `EntraTenantProof.expectsATenantProof`: OIDC keys come
 * from a discovery document at a Microsoft host, always; SAML keys are Microsoft's only when Keycloak downloaded them
 * from the descriptor address axonia derived. An unrecorded root is read as a pasted certificate, exactly as the
 * backend refuses it.
 */
export function restsOnMicrosoftsKeys(connection: SsoConnection): boolean {
  return (
    federatesMicrosoftDirectory(connection.provider) &&
    (connection.protocol === "OIDC" ||
      connection.samlTrustRoot === "DESCRIPTOR_URL")
  );
}

/**
 * Whether axonia builds this connection's SAML metadata address rather than being handed one.
 *
 * Mirrors the backend's `SamlMetadataUrlSource`, which derives the address from the directory ID
 * and the application ID for a Microsoft directory and refuses one sent in the body. Keycloak, not
 * axonia, dereferences that address, from inside the private network where no outbound guard sees
 * the request, so which connections derive it is a security fact rather than a form preference.
 *
 * The pair, not the provider alone: the same directory speaking OIDC derives an issuer instead, and
 * has no metadata document anywhere.
 */
export function derivesItsMetadataUrl(
  provider: IdpProvider,
  protocol: SsoProtocol,
): boolean {
  return protocol === "SAML" && federatesMicrosoftDirectory(provider);
}

export const spMetadataSchema = z.object({
  entityId: z.string(),
  metadataUrl: z.string(),
});

export type SpMetadata = z.infer<typeof spMetadataSchema>;

/**
 * One brokered sign-in test, authorised in advance. Mirrors `SsoConnectionService.TestTicket`.
 *
 * The plaintext arrives once and is never stored, so it lives no longer than the panel that
 * shows it: a reload mints a new one rather than recovering this one.
 */
export const testTicketSchema = z.object({
  ticket: z.string(),
  expiresAt: z.string(),
});

export type TestTicket = z.infer<typeof testTicketSchema>;

// Provider config: mirrors backend SsoProviderConfig
interface OidcProviderConfig {
  issuer: string;
  clientId: string;
  clientSecret: string;
  scopes?: string;
  /**
   * What becomes of the secret being sent. `UNKNOWN` is never sent from here: the console's whole
   * job on this field is to stop a secret being written with nothing said about it, and the backend
   * records an omitted choice as `UNKNOWN` rather than refusing it.
   */
  secretExpiry?: "DATED" | "NEVER_EXPIRES";
  /**
   * An ISO-8601 instant, carried only alongside `DATED`. The backend refuses a date sent without it
   * and refuses `DATED` without a date, so the two are composed together in `oidcCredential` rather
   * than set from two places.
   */
  secretExpiresAt?: string;
}

interface ProviderConfig {
  oidc?: OidcProviderConfig;
  samlMetadataXml?: string;
  samlApplicationId?: string;
}

// Request bodies: field names match backend records exactly
export interface CreateSsoConnectionBody {
  protocol: SsoProtocol;
  displayName: string;
  emailDomains: string[];
  provider: IdpProvider;
  aadTenantId?: string;
  providerConfig: ProviderConfig;
}

/**
 * What `PUT /sso/connections/{id}/details` carries: the two fields that are the customer's own
 * words rather than anything axonia checked.
 *
 * Deliberately not a subset of {@link UpdateSsoConnectionBody} by omission. That body replaces the
 * whole connection and demands the credential again, which a console can never supply, so a name
 * and a declared domain need a shape with no place to put one.
 */
export interface UpdateConnectionDetailsBody {
  displayName: string;
  emailDomains: string[];
}

export interface UpdateSsoConnectionBody {
  displayName: string;
  emailDomains: string[];
  provider: IdpProvider;
  aadTenantId?: string;
  providerConfig: ProviderConfig;
}
