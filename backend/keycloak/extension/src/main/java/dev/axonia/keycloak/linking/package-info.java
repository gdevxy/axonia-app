/**
 * The axonia Keycloak server extension: the first-broker-login authenticators that keep a member one person when the
 * identity they arrive with changes shape.
 *
 * <p>
 * Two of them, and the order they run in is part of the design. {@code axonia-sibling-link} keys on the upstream
 * subject and never leaves the connection it arrived on, so it recognises a member arriving on a second alias of their
 * own SSO connection - see [[docs/roadmap/0074-the-rename-that-made-a-stranger]]. {@code axonia-succession-link}
 * deliberately CROSSES connections, keying on an address inside a window a customer opened and only for somebody who
 * already holds a federated identity on an alias of the predecessor connection, which is how a member survives their
 * company moving to a new IdP - see [[docs/roadmap/0073-the-company-changed-the-person-did-not]].
 *
 * <p>
 * Both sit ahead of Keycloak's {@code idp-create-user-if-unique}, installed there by
 * {@code backend/keycloak/configure-first-broker-login.sh}. An authenticator in no flow does nothing, and one behind
 * that step never gets the chance: it creates a brand new local user for any arrival it does not recognise.
 */
package dev.axonia.keycloak.linking;
