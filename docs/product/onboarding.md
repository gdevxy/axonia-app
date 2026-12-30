# Product: Onboarding

- **Status:** Live - a person's first arrival at a community they belong to earns them one product-authored guide, and never a second.
  The **organizer path** names the six places worth knowing about a community that is empty; the **member path** names what the anchor community made, what it last did, what is on next, and what it is weighing up.
  Each member step is pointed at a real thing, resolved once and frozen as a plain route and label, so a step says what the community held on the day the person arrived rather than following a destination that moves.
  A step ticks by arriving at its own frozen route; there is no self-check and no detection of the underlying act.
  A progress ring in the top bar carries the path onto every page and opens the step list; one press of Hide closes the path for good, and so does visiting the last step.
  Nothing is granted, credited, counted or sent when a path finishes: the chip is simply gone on the next render.
- **Context:** `dev.axonia.onboarding` (backend) · `src/features/onboarding` (frontend)
- **Roadmap:** [[docs/roadmap/0086-onboarding-paths-for-new-members]]
- **Decision:** [[docs/adr/0034-a-reaction-is-not-appreciation]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]]
- **Updated:** 2026-12-29

## Purpose

A person who arrives in axonia for the first time meets a product that assumes prior knowledge of it, and there are two opposite ways that fails.

A new organizer stands in front of a community with no session, no artifact, no backlog and nobody in it.
Every section of the rail is available and every one is empty, which is the least informative state the product has.

A new member lands on an established community that shows a session catch-up, the Library's newest, most-loved artifacts, trending tags and new members at once.
Each of those is correct and none of them says where to start.

Neither failure is a gap in content, because the content already exists.
Both are a sequencing problem, and this context exists to answer one question - where to start - once, and then to get out of the way.
It is deliberately a guide and not a curriculum: it points at places, records nothing about how anyone did, and ends quietly.

## Ubiquitous language

- **Onboarding path** - the one guide a person is ever given: a variant, an anchor community, and an ordered list of steps.
  One per person, once, for the life of the account, across every organization they ever belong to.
- **Variant** - which of the two product-authored guides a path is, **organizer** or **member**.
  Decided at the moment the path is assigned and never revisited.
- **Anchor** - the community the path is about.
  It supplies the routes the steps point at and the things the member path names, and it is fixed at assignment.
- **Step** - one place or thing worth reaching, carrying its own frozen route, an optional detail, and whether it has been visited.
- **Step key** - the domain name of a step, which decides what the step *is* and where it sits in the order.
  It is a backend enum per variant, so "six steps, in this order" is a domain fact rather than markup.
- **Detail** - a copy of what a step points at, taken once at assignment: an artifact's title, a session's title, a topic's title.
  Absent for a step that names a place rather than a thing.
- **Visit** - arriving at a step's own frozen route.
  It is the only thing that ticks a step; a path has no other notion of progress.
- **Assignment** - the one-time act of creating a path, triggered by the first arrival at a community the person belongs to.
  It is idempotent: a person who already has a path is handed the one they have, whatever community they have just arrived in.
- **Closure** - the end of a path, reached either by visiting every step or by dismissing it.
  A closed path never reopens and is never replaced.
- **State** - the only five answers about a person's onboarding: **never assigned**, **open**, **elsewhere**, **completed**, or **closed**.
  Elsewhere is an open path whose community cannot be reached from here: it belongs to another Organization than the current one, was archived, or the person left it.
  Nothing is shown for it and nothing new is assigned; the path is back as soon as its community can be reached again.
  Never-assigned and open are kept apart so a closed path is never re-created.
  Completed and closed are both over and both render nothing; they are kept apart so that finishing can be marked and dismissing cannot be mistaken for it.

## Capabilities

- **Be given a guide, once.** The first time a person opens a community they belong to, a path is assigned to them for that community.
  A person who belongs to nothing is given nothing, because there is nothing yet to onboard them into.
- **Follow the organizer path.** Somebody who holds the organizer role in the anchor community is given six steps, in the order each starts to matter to a community that is empty: look and feel, sessions, ideas, members and roles, library, and health.
  All six name places rather than things, every one exists for any community, and an organizer opens every management axis, so all six are reachable from the first day.
- **Follow the member path.** Somebody who joined an established community is given up to five steps, four of which are pointed at something that community actually has: the one everybody references, what happened last time, what is on next, what the community is weighing up, and then declaring their own expertise.
  A step whose thing does not exist is not shown, and a community with none of the four produces no member path at all.
- **Carry the progress onto every page.** A progress ring sits in the top bar of the global, community and settings surfaces, on desktop and on mobile alike, showing how many of the path's steps have been seen.
  The documentation surface is deliberately left out: it owns its own slim bar and its own way back.
- **Read the steps and jump to one.** Opening the ring lists every step under a title for the variant, the count seen, and a bar showing how far along the path is.
  Each step carries a marker, its name, and a smaller line saying what is kept there or, where the step names a thing, that thing's own title or date.
  A step not yet visited is a link straight to it; the first of them carries the only Open affordance in the panel, because the path is an order rather than a menu.
  A visited one wears a tick, is struck through, drops its second line and is no longer a link.
- **Tick a step by arriving at it.** Navigating to a step's frozen route records the visit, whether the person got there from the panel or by any other route.
- **Hide it.** One press of Hide in the panel closes the path immediately, with no confirmation and no way back.
- **See the finish marked, once.** The last visit closes the path, and for a few seconds the ring is replaced in place by a chip that says the path is done, with a burst that fires once.
  Then it is gone for good, taking any open panel with it.
  Nothing has to be dismissed, and a page loaded after the fact marks nothing: the finish is a moment, not a state a person returns to.
- **Take the record away.** A person's path and its steps are part of their own personal data export, and erasing a person deletes both outright.

## Model & rules

- **One path per person, for life, and globally.** Not one per community, and not one per organization.
  In a self-serve hub the community *is* the organization, so a per-organization rule would re-onboard somebody every time they joined another hub.
  A person is onboarded to axonia, not to a tenant, and the record is rooted at the person rather than at any Organization for exactly that reason.
- **The variant is decided at first arrival and frozen.** Role in axonia is per-community, not per-person, so the variant is fixed at the moment of assignment and never revisited.
  A member later promoted to organizer gets no second path, and neither does one who later creates their own hub.
  That is the rule as stated, with no exception: one path per person is a rule that can be said in a sentence, and the alternative is two flags and two triggers for a case that pays off once.
- **The trigger cannot be first sign-in.** A new enterprise member may belong to no community yet, and a member path would have nothing to point at.
  The first arrival at a community the person belongs to is the moment at which they are demonstrably either an organizer there or a member there, which is what decides the variant.
- **A path needs somewhere to point, or it is not assigned.** A caller who is not a member of the community they arrived in is given nothing.
  A community with no loved artifact, no session in either direction and no proposed topic yields no member path, because a path whose only step is the expertise page is worse than silence.
- **A step is visited, not completed.** Arriving at its route is what ticks it, and nothing else is looked at.
  The step that names the calendar ticks on reaching Sessions, not on a session existing.
  This is a deliberate weakening: the path's job is to show where things are, and a guide that cannot be satisfied is a guide people resent.
- **Each step's target is frozen at assignment and never re-read.** The route and the detail are stored as plain strings on the step and no other context is consulted again for the rest of the path's life.
  Matching on a route pattern would not survive the member path, where two steps can both be sessions and one arrival would tick both, so a visit is matched against the step's own full route and query string.
  The cost is a target that can go dead, because the artifact was deleted, the session cancelled or the session's page withdrawn; the step still ticks as long as the community itself opened.
  That is bounded, because a path is one-shot and closes.
- **A path is offered only where it leads somewhere.** The anchor community is compared by its identity, not by its name, since two Organizations may each hold a community of the same name.
  A page whose community could not be opened ticks nothing.
- **What a member step points at is decided once, and narrowly.** The most-loved artifact must have drawn at least one love, so an untouched library yields no step rather than a step pointing at an arbitrary row.
  "What happened last time" looks back one year and no further, because an older session is not what the community last did in any useful sense.
  The topic step takes the most-voted of the first fifty proposed topics rather than the top-voted of all of them: the backlog has no vote-ordered query, and a permanent read model to serve a guide that runs once was refused.
- **Completion and dismissal are both final.** Visiting every step closes the path, and Hide closes it at once.
  The record says closed either way, and a closed path is never reopened, replaced or re-offered.
- **Nothing is granted, recorded, aggregated or sent.** No badge, no points, no level, no streak.
  No notification, no email, no message of any kind at any point in the path's life.
  No count leaves this context, no aggregate is produced, and no analytics are kept on what anyone visited or abandoned.
- **A path is its owner's and nobody else's.** Both tables are isolated on the person rather than on an organization, for reads as well as writes, and no surface anywhere shows one person's onboarding to another.
- **Onboarding never breaks a shell.** It is additive chrome and fails silently in every direction: a failed read means no ring, a failed visit means the step ticks on the next matching navigation, and a failed assignment means the ring appears on the next community arrival.
  Nothing blocks, nothing warns, nothing retries in a loop.
- **A path outlives the hub it is about.** Closing an Organization never deletes a path and never re-onboards its people, because a path belongs to the person; it is simply no longer shown.
  Erasing a person deletes the path and its steps outright: a guide somebody was shown is not a record anyone needs kept, so there is nothing here to anonymise.
- **A step is named with the word the menu uses.** The panel calls a place exactly what the menu calls it, so the guide and the navigation never name the same page two different things.
  Several member steps therefore share a title, and it is the smaller line below that tells them apart, prefixed by what the step is pointing at.
- **Steps are domain; their names are presentation.** The backend owns the step key, the order, the frozen route and the frozen detail, and the frontend owns only the member-visible name of each key.
  The design placed the route on the frontend as well; freezing the target made that impossible, because a frozen target is the thing the route *is*.
  The frontend is otherwise a pure renderer and never writes a target back.
- **The expertise step's route left the design.** The member path's last step points at the community-scoped expertise page rather than the global one, so the whole path stays inside the anchor community.
- **The panel's own titles are impersonal.** "Get the community going" and "The way in" replace the second-person phrasings the mockup carried: the copy rule that bars we and you is gated, and a title is not exempt from it.

## Boundaries

This context owns **the path, its progress, and its closure**, and nothing else.
It deliberately does **not** own:

- **What the steps point at.** Artifacts belong to [[docs/product/knowledge-capture-and-discovery]], sessions and topics to [[docs/product/events]], a community's look and its health page to [[docs/product/communities-and-membership]] and [[docs/product/community-health-and-value]], and a person's declared skills to [[docs/product/expertise]].
  Each is read once, at assignment, through a narrow port, and a copy of what was found is kept; after that the path reads no other context again.
- **Who may be onboarded at all.** Membership and the organizer role live in [[docs/product/communities-and-membership]], consulted through one read-only seam that answers where the caller stands in one community, and never restated here.
- **Recognition.** Nothing is granted, credited or recorded when a path finishes.
  A completion badge is exactly what [[docs/product/participation-and-recognition]] excludes "by deliberate choice, not deferral", and [[docs/adr/0034-a-reaction-is-not-appreciation]] draws the line that keeps appreciation a single gesture with credit behind it.
  The roadmap item originally proposed micro-badges on completion; they were dropped against that standing decision, not deferred for scope.
- **Health and analytics.** No aggregate is produced, no funnel is computed, and no completion is visible to anybody but its owner.
  [[docs/product/community-health-and-value]] refuses per-person visibility on principle, and a drop-off funnel over six named steps in a community with a handful of new members comes close to naming individuals.
  Drop-off analytics were in the roadmap item's first draft and were refused on that ground rather than postponed.
- **Reaching out.** No message of any kind is sent at any point, and [[docs/product/communication]] is untouched by this context.
  Checkpoint nudges break no principle and were deferred rather than refused: they need a new message type, a member preference and an unsubscribe, and none of that answers "where do I start".
- **Authoring a path.** Both paths are product-authored, which is why there is no editor, no per-community path and no staleness to manage.
  An organizer-authored sequence points at specific things, specific things go stale, and keeping them fresh is organizer toil with no good answer.

Gamification and completion analytics are therefore out of scope **by decision, not by deferral**, and anything that counts, ranks, aggregates or rewards a path reverses those decisions rather than extending this context.
