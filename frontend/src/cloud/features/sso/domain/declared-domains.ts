import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";

/**
 * Every domain this step has to show, which is not the same as every claim.
 *
 * A connection can declare a domain the Organization never claimed - the old connection form wrote
 * the two independently - and listing only claims left that domain invisible here while the index
 * marked it "not routing", with nothing anywhere able to take it off. It appears as an unproved
 * claim, which is what it is: declared, unproved, routing nobody.
 */
export function withDeclaredButUnclaimed(
  claims: readonly EmailDomainClaim[],
  declared: readonly string[],
): EmailDomainClaim[] {
  const claimed = new Set(claims.map((claim) => claim.domain));
  const orphans = declared
    .filter((domain) => !claimed.has(domain))
    .map((domain) => ({
      domain,
      recordName: "",
      recordValue: "",
      verifiedAt: null,
      proofMethod: null,
    }));
  return [...claims, ...orphans];
}

/**
 * Whether this connection declares a domain it is not currently routing, which is what a lapsed DNS
 * proof or a revoked claim looks like from here.
 *
 * Read rather than counted, because the two lists are only a subset by convention: the backend
 * derives the routed set by intersecting the declared one with what the Organization proves, and a
 * length comparison would answer the wrong thing the day that stops holding.
 *
 * **The two sides are not in the same shape, and comparing them raw asserts a lapse that has not
 * happened.** `routedDomains` is built from `ConnectionRoute.domain`, which the backend normalises;
 * `emailDomains` is what an administrator typed, stored verbatim - joined on commas and split back
 * with no trim, and `EmailDomainClaims` says a row written before that table existed may carry
 * anything at all. So a connection declaring `Acme.Example`, or a second domain saved with the space
 * after the comma, routes perfectly well and would be reported lapsed. `ConnectionRow` normalises at
 * the same seam for the same reason; this does it here so both callers get it.
 *
 * Two places need the fact and neither is about drawing a domain list. A succession's reach is
 * bounded by it twice over: `SuccessionService.reprovision` cannot take the relaxation off the
 * provider of a domain that has stopped routing, so closing does not reach it until the window's
 * original end; and `validRewrites` refuses a rewrite naming a domain no `sso_connection_domain` row
 * routes, so the picker cannot offer one either.
 */
export function hasUnroutedDomain(
  declared: readonly string[],
  routed: readonly string[],
): boolean {
  return declared.some(
    (domain) => !routed.includes(domain.trim().toLowerCase()),
  );
}
