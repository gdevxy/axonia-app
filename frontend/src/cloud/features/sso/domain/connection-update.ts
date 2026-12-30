import type {
  SsoConnection,
  UpdateSsoConnectionBody,
} from "@/cloud/features/sso/domain/sso-connection";

/** Everything an update body carries other than the provider configuration itself. */
export type CarriedForward = Omit<UpdateSsoConnectionBody, "providerConfig">;

/**
 * The unchanged half of an update body.
 *
 * `PUT /sso/connections/{id}` replaces the whole connection, so a step that edits one part has to
 * carry every other part forward untouched. Written once because it had been written three
 * times, in the Credentials step, the Connect step and the old metadata dialog: each copy sits
 * well under jscpd's `minTokens: 50`, so a new field on {@link UpdateSsoConnectionBody} would
 * have been silently dropped by whichever copy was missed, and the connection would have lost it
 * on the next save from that step.
 *
 * `aadTenantId` is spread conditionally rather than passed as null because the body's field is
 * optional: sending it explicitly absent is what "unchanged" means to the backend. A caller that
 * actually edits the directory ID spreads its own value after this one.
 */
export function carriedForward(connection: SsoConnection): CarriedForward {
  return {
    displayName: connection.displayName,
    emailDomains: connection.emailDomains,
    provider: connection.provider,
    ...(connection.aadTenantId === null
      ? {}
      : { aadTenantId: connection.aadTenantId }),
  };
}
