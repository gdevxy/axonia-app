# Product: Bookmarks

- **Status:** Live - a member can privately save both artifacts and sessions, keep them in one personal library, optionally say whether a saved artifact helped, and the community gets an anonymous demand and applied-value signal for free
- **Context:** `dev.axonia.bookmarks` (backend) · `src/features/bookmarks` (frontend)
- **Roadmap:** [[docs/roadmap/0018-deeper-community-health]]
- **Updated:** 2026-11-09

## Purpose

A Community of Practice produces things worth returning to: a captured talk or RFC, and the gatherings themselves.
This context gives a Member one **private shortlist**, a place to *save* anything worth coming back to and re-find it later, without it being a public act.
Saving is driven by the member's own benefit, a personal reading list and watchlist, and *because* it is self-motivated the community gets an **honest, anonymous signal** of which knowledge draws interest and which actually helped, with no surveillance and no begging for altruistic clicks.
Saving is a cross-cutting concern in its own right: it belongs to no single kind of thing, which is exactly why it lives here rather than inside knowledge or events.

What this context sees is the deliberate half of reuse, and only that half.
Somebody who found an artifact, opened it, used it and never saved it is invisible here by construction, and counting that person is [[docs/product/knowledge-capture-and-discovery]]'s job, not this one's.
The signal these saves produce is therefore the narrower, more committed one: not how far the community's output travelled, but what somebody wanted to keep.

## Ubiquitous language

- **Bookmark (saved item)** - a member's *private* marker on something that already exists, kept to return to later.
  A personal relationship to a thing, distinct from *capturing* it (which is what puts an artifact in a community's library).
  Who saved what is never shown to anyone.
- **Saveable** - the kinds of thing a member can bookmark.
  Today: an **artifact** (owned by knowledge) and a **session** (owned by events).
  One *save* gesture spans every kind; the model is open to more kinds without a new mechanism each time.
- **Saved library** - the member's own collection of their bookmarks, spanning kinds and communities.
  A private reading list and watchlist, never a community surface.
- **Helpful** - an optional, changeable answer a member may give on a saved *artifact*: *helped*, *didn't help*, or left unanswered.
  The honest signal of **applied** value: did the knowledge actually help someone.
  It is an artifact concern only; a saved session carries no "helpful" question.
- **Demand (interest)** - the anonymous, community-level count of how often a community's artifacts are saved; a contributor's saves of their own artifact don't count toward it.
  It is a deliberate act by construction, which is what makes it a small number and a meaningful one: somebody thought a thing was worth keeping.
- **Applied value** - the anonymous, community-level count of confirmed "helpful" answers.
  It is the deepest claim the product makes about a piece of knowledge, and the only one that says it was of use rather than merely wanted.

Demand and applied value are the two lower readings of the community's reuse funnel, which runs from opened to saved to confirmed helpful.
The widest reading, how often the community's artifacts were opened at all, is counted by [[docs/product/knowledge-capture-and-discovery]] and is not this context's to produce or to claim.

## Capabilities

- **Save anything worth returning to.** A member bookmarks any artifact or any session with one gesture, and can unsave it, with a brief chance to undo right after, so an accidental removal is never final.
  The save is personal: it carries no public count and reveals nothing to other members.
- **Keep one personal library across kinds.** A member browses everything they've saved in a single place, artifacts and sessions side by side.
  They can filter by **kind** (everything, artifacts only, or sessions only), search their saves, narrow artifacts by type, narrow by community once they've saved across more than one, and sort by recency (the default), oldest, most loved, or title.
  A "to review" backlog filters down to saved artifacts they haven't yet marked helpful.
  The list loads incrementally so it stays workable at hundreds of saves.
- **Find a community's saves where each kind already lives.** Inside a community there is no separate saved page: a **Saved** filter on the Library narrows its search to the member's saved artifacts, each card carrying the "did this help?" answer, and a **Saved** view beside the Schedule's timeline and calendar lists the member's saved sessions there, latest first.
  The "View" link on a save's confirmation opens the matching one, and the old `/communities/:slug/me/saved` address lands on the Library's.
  `/me/saved` stays the one list that spans every community and both kinds, and the only home of the "to review" backlog.
- **Reach a saved thing.** From the library a member jumps straight back out to a saved artifact's content, or in-app to a saved session's page, which the saved row carries into the page as it opens.
  A saved session is named exactly as its page names it: its first titled talk, else its own title.
- **Say whether a saved artifact helped.** On a saved artifact, in the saved list or the Library's saved filter, never nagged elsewhere, a member can optionally answer "did this help?" and change or leave the answer later.
- **Give the community an honest reuse signal.** Purely as a by-product of members saving for themselves, the context exposes anonymous, community-level counts of demand and applied value for the health context to read.

## Model & rules

- **Saving is private.** A member's bookmarks and their "helpful" answers are theirs alone; no other member, and no organizer, ever sees who saved what.
  The only thing that ever leaves is an anonymous, community-level aggregate.
- **One gesture, many kinds.** A bookmark names *what kind* of thing it marks and *which* one; a save is always a personal relationship to something that already exists, never a way of creating it.
- **A save is interest; a "helpful" is applied value.** The two are deliberately kept apart: wanting a thing is not the same as it having helped.
  "Helpful" applies to artifacts only; an unanswered "helpful" is never guessed; and a contributor saving their own artifact is allowed as personal utility but never inflates the community's demand signal.
- **Every signal here is a gesture somebody chose to make.** Nothing in this context is observed; a save happens because a member decided to keep something, and a "helpful" because they decided to answer.
  That is what the counts are worth and what they may be read as, and it is why the wider question of whether knowledge was reached for at all is answered elsewhere.
- **You can only save a member's own community's things, once each.** Saving requires membership of the community the thing belongs to, and a given member saves a given thing at most once.
- **Everything is tenant- and community-scoped.** Bookmarks never leak across organisations or surface outside the saving member.

## Boundaries

This context owns **saving** and the **anonymous demand and applied-value signals** that fall out of it.
It deliberately does **not** own:

- **The things being saved.** Artifacts belong to [[docs/product/knowledge-capture-and-discovery]] and sessions to [[docs/product/events]].
  This context references them by identity and reads a lightweight summary of each through a read-only seam; those contexts don't know they're saveable and store no bookmark data.
  Note the naming overlap: knowledge's own "save from a session" means *capturing* an artifact from a talk, a different act that creates library content, not a private bookmark.
- **How often an artifact was opened.** An opening happens to an artifact and its link, so it is counted by [[docs/product/knowledge-capture-and-discovery]], which owns both, even though this context happens to hold the other reuse signals.
  The boundary has a cost this context pays and is worth naming: because it cannot see into the library, excluding a contributor's own saves means keeping its own copy of whose work each saved artifact was, on the save itself.
  That copy is personal data about somebody other than the saver, so erasure anonymises it rather than deleting the row.
  Knowledge, owning both sides, needs no such copy.
- **Interpreting reuse into vitality.** Turning demand and applied value, alongside the openings knowledge counts, into a reading of the community, a reuse funnel and a diagnosis of what's thriving or fragile, belongs to [[docs/product/community-health-and-value]].
  This context records the honest acts and exposes only their anonymous aggregate; health interprets them.
- **Who may participate.** Membership and the organizer role live in [[docs/product/communities-and-membership]], consulted through a single read-only seam ("is this user a member here?").
