# Roadmap: A session with a name

- **Status:** Shipped
- **Stakeholders:** Member (primary)
- **Theme:** Identity & access
- **Date:** 2026-08-31
- **Product:** [[docs/product/identity.md]]

## Problem / Opportunity

The Signed-in sessions page lists a member's open sessions so they can end any they do not recognise.
It gives them nothing to recognise one by.

A member looking at their own page today sees six rows carrying the same IP address, the same relative timestamps, and no other distinguishing mark.
Every row is a candidate and none of them is identifiable.
The page asks a security question and withholds the only fact that could answer it.

## Why it matters

This is the page a member reaches for at the worst moment: a lost laptop, a shared machine they forgot to sign out of, a mail saying somebody signed in from somewhere new.
At that moment the page has one job, and a list of identical rows cannot do it.
Either the member ends everything, losing every other device to a precaution, or they end nothing and the intruder stays.

There is a second cost, quieter and longer-lived.
Enterprise customers arriving through their own identity provider ask what a member can see and revoke about their own account.
"A list of IP addresses" is a thinner answer than the question deserves, and thinner than what the account console of the identity provider sitting behind it already offers.

## The constraint this turned on

Keycloak does not know.
Its admin session representation carries an id, an address, two timestamps and a client map, and nothing about the browser or the machine.
The device shown in Keycloak's own account console is parsed from a user agent it keeps to itself, behind an API that would require handing every axonia access token the run of a member's Keycloak account.

So this is not a field to fetch.
It is a fact axonia has to observe for itself, from the requests it already serves, or not have at all.

## What good looks like

A member scanning the list recognises their own devices without thinking about it, and anything they do not recognise stands out by contrast.
A row says what the browser said and never more than that: a device axonia never got to observe says so plainly rather than being filled in with a guess.

## What shipped

Each row on the Signed-in sessions page is named by the device it was reached from, with the address demoted to one fact among three.

The device is not fetched, because there is nothing to fetch: probed live against the running realm, the identity provider's session record carries an id, an address, two timestamps and a client map, and nothing about the browser.
So axonia observes it for itself, from the `User-Agent` on the requests a session already makes, debounced to one write per session per ten minutes and keyed by the session id on the caller's own token.

The label lives in Redis under an expiry matching the identity provider's own idle timeout, not in Postgres.
A session's device is worthless the instant that session ends, so its natural lifetime is a cache's, and the alternative would have cost a migration, a personal-data footprint, an exporter, an eraser, a purger and a sweep for data nobody can read but the member already looking at it.
The consequence is recorded rather than glossed, in the design document and in [[docs/product/identity.md]]: this is personal data outside the Postgres-bounded gate of [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]], bounded instead by storing a parsed label rather than a raw user agent, by an expiry on every record, and by forgetting a label when its session ends.

Nothing is invented. A session axonia never served a request for says it has no recorded device, in the row and in the confirmation that ends it, rather than borrowing a placeholder that a member could not tell apart from an observed one.
