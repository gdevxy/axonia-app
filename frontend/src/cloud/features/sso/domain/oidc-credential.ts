/**
 * What an administrator has said about the secret being written, before it is a request.
 *
 * `""` is "nothing chosen yet", which is a state the form refuses rather than a state it sends.
 * `UNKNOWN` is deliberately absent: the backend records an omitted choice as unknown on its own,
 * so the console never has to name that state, and offering it would make forgetting the date a
 * thing an administrator could choose on purpose.
 */
export type SecretExpiryChoice = "" | "DATED" | "NEVER_EXPIRES";

export interface OidcCredentialInput {
  issuer: string;
  clientId: string;
  clientSecret: string;
  scopes: string;
  secretExpiry: SecretExpiryChoice;
  /** ISO `YYYY-MM-DD` as the date field round-trips it, or `""` while none is picked. */
  secretExpiresAt: string;
}

export interface OidcCredential {
  issuer: string;
  clientId: string;
  clientSecret: string;
  scopes?: string;
  secretExpiry?: "DATED" | "NEVER_EXPIRES";
  secretExpiresAt?: string;
}

/**
 * The date as the backend takes it: an instant, at the start of the chosen day in UTC.
 *
 * The field is a calendar date because that is what a provider shows the administrator copying it,
 * and the column is an instant because everything else axonia stamps is one. Fixing the time zone
 * here rather than letting the browser's decide is what keeps the same typed date from being stored
 * as two different instants in two offices.
 */
function instantOf(day: string): string {
  return `${day}T00:00:00Z`;
}

/**
 * The expiry exactly as it is sent, and structurally incapable of the two shapes the backend
 * refuses under `SSO_SECRET_EXPIRY_INVALID`.
 *
 * A date rides along only on the `DATED` branch, so a date left behind in the field after the
 * choice is flipped to "does not expire" is dropped here rather than refused there. `DATED` with no
 * date is not composed at all; the form refuses it before this runs, and this returns the choice
 * alone if it ever does not.
 */
function expiryOf(input: OidcCredentialInput): Partial<OidcCredential> {
  if (input.secretExpiry === "") {
    return {};
  }
  if (input.secretExpiry === "NEVER_EXPIRES" || input.secretExpiresAt === "") {
    return { secretExpiry: input.secretExpiry };
  }
  return {
    secretExpiry: input.secretExpiry,
    secretExpiresAt: instantOf(input.secretExpiresAt),
  };
}

/**
 * The credential exactly as it will be sent, so validation and the write see the same values.
 *
 * Shared by the two places that compose one: the dialog that creates a connection and the
 * Credentials step that rewrites it. The secret is deliberately not trimmed - a leading or
 * trailing space in a generated secret is a character of the secret.
 */
export function oidcCredential(input: OidcCredentialInput): OidcCredential {
  const scopes = input.scopes.trim();
  return {
    issuer: input.issuer.trim(),
    clientId: input.clientId.trim(),
    clientSecret: input.clientSecret,
    ...(scopes === "" ? {} : { scopes }),
    ...expiryOf(input),
  };
}
