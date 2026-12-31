/**
 * What an axonia SSO connection asserts about a person counts only inside the Organization the connection belongs to.
 *
 * <p>
 * An address reaches the account when its domain is a proven domain of that Organization, and a group is stored with
 * the alias that asserted it. The OIDC and SAML providers, registered here under Keycloak's own ids with a higher
 * order, settle both for every arrival, whichever importers they have. The attribute importers, replaced the same way,
 * only hand over what the connection asserted. The user profile provider keeps an address read-only on Keycloak's
 * pages.
 *
 * <p>
 * Google and GitHub, replaced likewise, hand over an address only when it is verified. For every provider, an account
 * is linked by signing in through it and by nothing else.
 */
package dev.axonia.keycloak.assertion;
