# Roadmap: Meet engineers where they already are

- **Status:** Shipped
- **Stakeholders:** Member (primary) · CoP Leader (secondary, who is the integration today)
- **Theme:** Communication & reach (new)
- **Date:** 2026-07-31

## Problem / Opportunity

Email is the weakest available channel for the exact audience axonia serves.
Engineers live in their editor and in Slack or Teams; a guild announcement in the inbox competes with every other notification an enterprise generates, and loses.
The community's channel already exists in the chat tool, and it already has the right people in it - so today the leader *is* the integration, reading axonia and retyping it into the channel by hand.
Inside the app the gap is smaller but real: a notification centre only tells the truth at the moment the page was loaded, so a member sitting on a session page learns nothing until they reload.

## Why it matters

This is a channel-fit bet, not a new-capability bet.
The messages already exist; the claim is that the same message posted into a community's chat channel is seen by people who would never have opened the email, and that this is where an engineering audience actually is.
It is plausible and unmeasured, so the brief should not promise a lift.
Two things are firmer.
The leader stops being a manual relay, which is the same invisible labour [[docs/roadmap/0047-a-voice-for-the-session]] set out to retire, finished properly.
And a second channel is what makes a preference model worth having at all - a member choosing *where* is a far more useful control than a member choosing only *whether*, and it is the pressure valve for anyone drowning in axonia mail.

## Sketch

The messages [[docs/roadmap/0047-a-voice-for-the-session]] and [[docs/roadmap/0048-the-periodic-roundup]] already produce, delivered outward into a community's chat channel through a webhook a leader configures once, and inward as live push so the in-app notification centre updates without a reload.
Channel configuration belongs to the community; a member's own per-channel preferences stay theirs.
Deliberately one-way to begin with: axonia speaks into the channel, it does not listen.

The in-app centre is also where a delivered message finally acquires a lifecycle, and this item should carry that rather than leave it homeless.
Mail leaves and is gone, so the outbox keeps every row it has ever written, forever, each with its own full copy of that message's facts; nothing removes them but the teardown of the whole organization.
[[docs/roadmap/0048-the-periodic-roundup]] turns that into one stored row per employee per quarter.
A centre that shows a member their own messages has to answer read, dismissed, and delete-all regardless, and answering those is what finally lets a stored message carry an expiry date instead of accumulating into an archive nobody reads.

This item was framed as one bet and turned out to be three.
The design above takes only the first: the outbound chat channel.
The in-app notification centre, the read / dismissed / delete-all lifecycle, the expiry that stops the outbox accumulating forever, and live push are independent of it and need their own item.
They have one: [[docs/roadmap/0056-somewhere-for-a-message-to-land]], which takes the centre, the lifecycle and the expiry, and declines live push.

The first bet shipped as exactly one webhook per community, and that turned out to be a slot rather than a model: a guild working across two Slack channels, or across Slack and Teams, could not be served at all.
A community now holds a list of named destinations instead, each with its own health and its own repair path.
That is a correction within this bet rather than a new one, so this item stays Shipped; what changed is the shape of the channel, not the claim that a chat channel is where an engineering audience is.

## Open questions

- An incoming webhook is the cheap start but it is per-channel, unauthenticated and impersonal. A real Slack or Teams app buys identity, threading and interaction, and costs app review and a store listing. Which is the actual bet, and does starting with webhooks make the app harder to reach later?
- A community's chat channel is not a community's membership. Posting to it reaches people who consented to nothing through axonia, and possibly a wider audience than the community itself. Is that a discovery channel or a leak? It bears directly on what content is safe to put in the message.
- Relationship to [[docs/roadmap/0008-bot-as-interface]], still an Idea. Is one-way outbound the first half of that bet, or a separate thing 0008 should eventually absorb?
- A revoked webhook fails silently and forever. Who finds out, and how, when a community's channel has quietly stopped receiving anything?
- Does live push earn its complexity? A Railway-style notification centre works perfectly well refreshing on navigation, and a persistent connection is a real operational cost for a badge count.
- Is Teams a requirement now or later? Enterprise tenants federate through Entra, which makes Teams the likelier of the two there while Slack is the likelier one for self-serve hubs.
- Who pays the attention cost when a channel is shared? One member's opt-in posts into a room the whole team reads.
- An expiry date cuts against two promises already shipped. A sender can read what became of a message it sent, and an organizer can preview an already-enqueued one from its own frozen facts; both go dark once rows age out. Does the record of *what happened* outlive the *content* of the message, or do they expire together?
- Whose deletion is it? A member clearing their own centre and an organization ageing out its outbox are two different acts on the same rows, and neither may quietly destroy what the other relies on.

## Success signal

A community configures a channel and still has it configured three months later.
The behavioural signal is that manual cross-posting stops, and that members arrive on session pages from the chat channel rather than from email.
A useful secondary reading: among members who gain a chat channel, email opt-outs rise without a fall in click-throughs, which would mean the message is landing better rather than landing less.
