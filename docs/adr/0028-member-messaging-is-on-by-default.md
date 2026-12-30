# ADR-0028: Member messaging is on by default, with a per-member opt-out and an organization kill switch

- **Status:** Accepted
- **Date:** 2026-08-02
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0047-a-voice-for-the-session.md]]

## Decision

**A member receives the session-upcoming notice and the session wrap-up unless they, their community, or their organization has turned it off.**
`communication_preference` records only an opt-out: an absent row means enabled, so the default costs no writes and a member who never visits the settings page has no rows at all.
The organizer-only `SESSION_AWAITING_CLOSE` nudge follows the same default.

A member belongs to the community the message concerns, and the message reports that community's own activity - a session coming up, a session's wrap-up once it has been held.
That is service mail in the sense a repository notification is: sent because of a relationship the member already has, not to market anything, so defaulting to reach is defensible in a way defaulting a marketing message on would not be.
Defaulting to off was rejected on the same reasoning the design worked through: nobody visits a settings page to request more mail, off-by-default is safe and near-unused, and it would make the feature's own success signal - do wrap-ups reach people who were not in the room - unobservable from day one.

Two things are what make the on-by-default stance defensible rather than merely convenient, and both ship alongside it rather than after it:

**A real unsubscribe, by two mechanisms.**
`SmtpDelivery` sets `List-Unsubscribe` and `List-Unsubscribe-Post: List-Unsubscribe=One-Click` on every outgoing message that carries an unsubscribe link, which is what Gmail's and Yahoo's bulk-sender rules require for one-click unsubscribe inside the mail client itself.
`UnsubscribeController` answers a `POST` to `/public/notifications/unsubscribe` with no sign-in: the token is the only credential, on the `/public/*` surface the edge already proxies, matching the precedent `PublicHubController` and `PublicInviteController` set.
`GET` is deliberately not accepted - a mail client's link-prefetcher issuing a `GET` to "check" the link must never be the thing that unsubscribes somebody.
`UnsubscribeTokens` signs an HMAC-SHA256 over `userId:organizationId:type`, so a leaked link can flip exactly one member's preference for one message type in one organization and nothing else.
The response is `204` regardless of whether the token verified, whether a row already matched, or whether anything changed, so the endpoint cannot be used to probe a link's state.
The HMAC secret is validated at startup with a pattern that rejects a value still containing `${`, because Spring's configuration binder does not fail on an unresolved placeholder - it binds the literal text - and an unresolved secret would otherwise sign every token in production with a string committed to this repository.

**An organization kill switch.**
`communicationsEnabled` is a boolean on `organization`, defaulting to `true`, changed only under the `ORGANIZATION_WRITE` permission.
`DeliveryGate` checks it first, before the row's message type is even resolved, because an organization whose members arrived through SCIM and never chose anything needs a lever that is not "ask four hundred people to unsubscribe individually" - one write turns off every message this feature, and any later one built on the same spine, ever sends for that tenant.

Underneath both, `communication_preference`, the community's own `notify_session_upcoming` / `notify_session_wrap_up` opt-outs, and live community membership are all re-checked at the moment a row drains rather than at the moment it is written, so a member who unsubscribes during the wrap-up's grace period is never mailed the message they just opted out of.

## Context

A member never explicitly asked for this mail, and an enterprise member did not sign up for axonia at all - they were provisioned.
That is the tension the design's own open questions named directly: on-by-default reaches everyone and risks a customer's first impression of axonia being unwanted mail; off-by-default is safe and mostly unused; there is no neutral choice.

The decision was made on what the mail actually is, not on caution.
It reports the activity of a community the recipient is already a member of, at a cadence they already implicitly agreed to by joining - it is not solicited in the way marketing mail is, and it is not unrelated to the relationship the way marketing mail can be.
Consent frameworks distinguish exactly this: service mail tied to an existing relationship is treated differently from marketing mail precisely because a working unsubscribe and a way to shut it off entirely make the relationship's terms visible and reversible, rather than because the recipient asked for each individual message.

The published privacy notice already discloses Resend as the sub-processor that delivers all of axonia's mail, so this decision introduces no new vendor and no new sub-processor disclosure.
What the notice lacked, and what this feature adds a section for, is a stated purpose resembling "telling you about activity in the communities you belong to" - the notice cannot honestly describe what axonia does with a member's data if it omits a channel that now exists.

## Consequences

- Every organization starts able to reach every member of every community by mail for these two message types, with no setup step required from the organizer.
- The unsubscribe mechanisms are not a later hardening pass; they exist in the same commits that ship the on-by-default behaviour, because an on-by-default default is only defensible with a working way out already in place.
- `DeliveryGate`'s four checks - organization kill switch, community opt-out, member preference, live membership - all run at drain, which is the only point that can see a preference changed after the message was enqueued but before it left.
  A row a check rejects is marked `SUPPRESSED` with the specific reason rather than deleted, which doubles as the answer to "why did I not get this" for whoever asks.
- This consent stance is now the one every later message type built on the same spine inherits by default, unless a future ADR makes a different case for a specific message.
- The privacy notice's "When axonia contacts you" section and its `WHEN_AXONIA_CONTACTS_YOU` category exist because of this decision, and its accuracy about what is sent, retained, and how to stop it is now a standing obligation the same way the rest of the notice is.

## Trade-offs

- On-by-default means some members' first experience of a community they joined quietly, or were added to via SCIM without engaging further, is unsolicited mail.
  The design accepts this against the alternative of an unobservable feature, and treats a rising unsubscribe rate over the first month as the honest signal that the default, the frequency, or the content is wrong - not something to be tuned around with softer defaults chosen in advance.
- The organization kill switch is coarse: one boolean turns off every message type for every community in the tenant at once.
  A leadership team that wants the wrap-up but not the upcoming notice has no organization-level lever for that; only the community-level opt-outs (per class, per community) or the member's own per-type preference reach that granularity.
- No supersession and no digest batching ship with this decision.
  A member of six communities receives six separate messages, and nothing here reduces that; it is recorded as a known limit of the feature rather than solved by narrowing the default instead.
