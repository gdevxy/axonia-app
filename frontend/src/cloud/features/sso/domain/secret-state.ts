import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";

/**
 * The expiry as a date rather than an instant, in UTC.
 *
 * The zone is fixed rather than the reader's, because the value is a day a provider showed an
 * administrator, and rendering it in a zone west of UTC turns midnight into the day before. The
 * test suite runs pinned to such a zone for exactly this reason.
 */
const EXPIRY_FORMAT = new Intl.DateTimeFormat("en-GB", {
  day: "numeric",
  month: "long",
  year: "numeric",
  timeZone: "UTC",
});

const NOT_RECORDED = "Set, expiry not recorded";

/**
 * Whether a dated expiry has already passed.
 *
 * A secret expiring exactly at `now` counts as expired, not as still current, because there is no
 * moment left in which it still works.
 *
 * Exported for the credential warning, which splits its danger arm off this same boundary. The two
 * modules used to carry a comparison each and a paragraph of prose promising they agreed; the prose
 * is gone because the predicate is now one function, and the import runs the same direction as the
 * `formatSecretExpiryDate` one already beside it, so no cycle is possible.
 */
export function hasLapsed(expiresAt: string, now: Date): boolean {
  return new Date(expiresAt).getTime() <= now.getTime();
}

/**
 * The stored expiry, in the fixed UTC formatting the rest of this module uses.
 *
 * Exported for the credential warning, which states the same date beside a warning chip rather
 * than restating this module's date handling with a formatter of its own.
 */
export function formatSecretExpiryDate(expiresAt: string): string {
  return EXPIRY_FORMAT.format(new Date(expiresAt));
}

/**
 * The dated sentence, and the one thing to say when a dated row arrives with no date.
 *
 * The database keeps the pair in agreement, so that shape cannot be stored. It is still the branch a
 * sentence naming a date would have to invent one for, which is the whole class of claim this module
 * refuses to make.
 *
 * A lapsed date reads "Expired", not "Set, expires": the credential warning chip shown above this
 * line on the same panel already says the secret has expired, and restating a past date in the
 * present tense underneath it would say the opposite in the same breath.
 */
function datedState(expiresAt: string | null, now: Date): string {
  if (expiresAt === null) {
    return NOT_RECORDED;
  }
  return hasLapsed(expiresAt, now)
    ? `Expired ${formatSecretExpiryDate(expiresAt)}`
    : `Set, expires ${formatSecretExpiryDate(expiresAt)}`;
}

/**
 * What axonia holds for this connection's client secret, in one sentence, and never the secret.
 *
 * Every sentence but the lapsed one begins "Set", and that is a fact rather than an optimistic
 * default: today an OIDC connection cannot exist without a secret, because `clientSecret` is
 * `@NotBlank` on the request and the mapper refuses an OIDC write carrying no `oidc` block at all.
 * That constraint landed on 2026-08-27, after this product went live, so a row written in the weeks
 * before it could in principle hold a blank secret - a credential that would fail every sign-in
 * through it, and one nothing on this model distinguishes from a working one in any case. The lapsed
 * sentence is the one exception, and deliberately so: it is not "Set, expired 1 August 2026", because
 * a secret is set and current, or set and no longer working, and the second of those is not a fact
 * about whether axonia holds a secret at all.
 *
 * There is no "not set" row to tell apart from a set one, and no field here that could tell them
 * apart if there were. `providerClientId` in particular cannot: it is null on every OIDC connection
 * written before it started being stored, all of which do hold a secret, so rendering "Not set" off
 * that null would report the ordinary older connection as having no credential at all.
 *
 * Null for SAML, which has no credential of its own to describe rather than an empty one.
 *
 * There is no masked placeholder anywhere near this, deliberately. Keycloak's own `**********` is
 * the cautionary tale: it reads as data, and only the write path knows it is a sentinel to swap
 * back, so somebody eventually saves the asterisks as the secret.
 *
 * The switch names all three states and carries no `default`, so a fourth one added to the read
 * model stops compiling here rather than quietly rendering "expiry not recorded" for it.
 *
 * `now` arrives as an argument rather than being read here, the same reason its neighbour
 * {@link import("@/cloud/features/sso/domain/credential-warning").credentialWarningView} takes one: the
 * boundary between "still current" and "expired" is something a test can hold still instead of
 * racing the real clock.
 */
export function secretStateOf(
  connection: SsoConnection,
  now: Date,
): string | null {
  if (connection.protocol !== "OIDC") {
    return null;
  }
  switch (connection.oidcSecretExpiry) {
    case "NEVER_EXPIRES":
      return "Set, does not expire";
    case "DATED":
      return datedState(connection.oidcSecretExpiresAt, now);
    case "UNKNOWN":
      return NOT_RECORDED;
  }
}
