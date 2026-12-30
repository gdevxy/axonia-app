# Roadmap: The shape of what a community knows

- **Status:** Shipped
- **Stakeholders:** Member (primary), CoP Leader (secondary)
- **Theme:** Discoverability
- **Date:** 2026-08-22
- **Succeeded by:** [[docs/roadmap/0089-a-map-of-contributions]], which keeps this item's layout and its rule that no person is a node, and changes the unit drawn from an area to a contribution

## Problem / Opportunity

The Expertise page can only be entered through a word the Member already has.
The search box wants a term; the topic cloud offers a bag of words sized by how many people know each one, with nothing between them.
A Member who is new to the community, or whose problem does not have an obvious tag name, cannot see the *shape* of the practice: what sits next to what, which corners run deep, where their own question belongs.
The one thing a community's accumulated vocabulary genuinely contains, and the one thing the cloud structurally cannot show, is the relationships between topics.

## Why it matters

Discovery today rewards the Member who already knows the vocabulary, which is exactly the wrong Member to optimise for: the ones who most need to find a practitioner are the ones newest to the practice.
Making the relationships visible turns the page from a lookup into an orientation surface, and it does so from evidence the graph already holds.
The honest value is faster orientation and reaching a practitioner through a topic the Member never would have typed, which is a leading indicator, not a business outcome.
A secondary and more defensible read comes for free from the same picture: which parts of what the community knows are thin, stale, or resting on one head.

## Sketch

An **alternative view** on the Expertise page, beside the search and the topic cloud rather than instead of them.
What the community's own activity says about its knowledge, read two ways at once: as structured lists that carry every fact, and as a map that puts those facts in space.
Two topics are linked when the same people practise both, and a topic's size is how many practise it.
Selecting a topic opens its neighbourhood rather than expanding the whole picture, so it stays legible at any community size.

Nothing here needs a taxonomy or a new kind of signal.
`expertise_signal` already holds one row per (person, tag, kind of evidence, when), which is exactly a person-to-topic edge list; the links between topics are a self-join over it, and the groupings fall out of running community detection on the result.
**There is no hidden knowledge of what the words mean**, which also means the product cannot honestly *name* a group it discovers, only point at the topic that anchors it.

The same map re-read through a **coverage lens** becomes an instrument, and there is more there than one reading:

- **Held by one** - a topic with a single practitioner.
- **Mostly one practitioner** - two or more practitioners, but most of the evidence is one person's work; a topic that looks covered and is not.
- **Going quiet** - practitioners still listed, nothing new in a long time.
- **Never taught** - artifacts or offers exist but no talk was ever given, which is a speaker shortlist rather than a risk.
- **Least connected** - few or no other topics share a practitioner with it: either a genuinely separate skill or a tag worth curating.

**No person is a node.** That is the load-bearing constraint, not a detail: drawing people would make a person with many links visibly bigger and more central than one with few, which is the people-leaderboard [[docs/product/expertise]] rules out, and it would render an opt-out as a conspicuous hole rather than an invisible absence.

## Decided: what a neighbourhood is, and what it is called

A neighbourhood is **derived, referable, and not owned**.
It is computed from the current graph, it can be filtered to and pointed at, and nobody edits or owns it.
Nothing is promised about permanence, which is what makes the whole thing tractable: detection returns a partition of the graph as it stands today, not an object with a life of its own, so a group is free to split or merge as the practice changes without anything having been broken.

It is named after its **anchor**: the member topic with the highest link weight to the rest of its own group.
Not the one with the most practitioners.
An anchor should mean "most central to this group", and the two measures genuinely disagree: a bridge topic can be large while most of its weight points *out* of the group, so it is not what holds that group together.

The name appears in three lengths, because the short form is a handle and the long form carries the truth:

| Surface | Text |
| --- | --- |
| Over the group on the map | `AROUND KAFKA` |
| Neighbourhood list | `around kafka` · `6 topics` |
| Accessible name and tooltip | `kafka, and 5 topics practised alongside it` |

"Around" is doing real work: it claims **proximity, not subject**, which is the only claim the evidence supports.
A group containing `postgres` is not *about* Kafka, but in this community it does sit next to it, because the same people practise both.

Below a floor of vocabulary size, or when detection comes back weak, **no groups are drawn at all**.
A small community yields one blob and some singletons, and labelling that asserts a structure that is not there.
The map still works without it, because the layout already places related topics near each other; it simply stops claiming where the boundaries are.

**The accepted cost:** as signals accrue, the anchor can change, and the label becomes `around postgres` with no cause the reader can see. That is the price of deriving rather than owning, and it is the right price, because the alternative is promising permanence to something that legitimately moves. Revisit if it reads as instability in practice.

**Declined, with reasons:** a curator-named neighbourhood, because a name needs something stable to attach to and a partition is not that; product-invented names such as "Streaming and data", because that puts a taxonomy nobody agreed to on top of a vocabulary that belongs to the community; naming a group by listing its top members, because it truncates on every surface and never becomes something that can be said or filtered; and a bare count, because it leaves every group interchangeable with every other.

## Decided: a coverage reading reports, it does not judge

The threshold question dissolved once the arithmetic was laid out.
Five lenses with binary flags fired sixteen times across twenty-three topics, touching nearly half the map, because a 60% concentration rule catches every topic where one person has two signals and another has one.
An instrument that is always alarming is one the reader learns to ignore, and each threshold defended would have been a number nobody could justify.

So **nothing is flagged. Everything is reported.**
Two of the readings are plain facts, because a topic either has one practitioner or it does not.
The other three are orderings with the measured value on show, so the reader judges and the product does not:

| Reading | Mechanism | Shown as |
| --- | --- | --- |
| Held by one | fact | `7 of 23 topics have a single practitioner`, then the list |
| Mostly one practitioner | topics with two or more practitioners, ordered by share | `kubernetes · 82% of 11 · Gus` |
| Going quiet | ordered by time since the last signal | `istio · 11 months ago` |
| Never taught | fact, ordered by how much material sits unused | `schema-registry · 3 artifacts, no talk` |
| Least connected | ordered by link count, ascending | `accessibility · no links` |

Showing the value is what does the work.
The three topics a 60% rule would have flagged now read `67% of 3`, which is dismissed at a glance as arithmetic rather than a finding, and nobody had to decide that on the reader's behalf.

The map highlights the leading few and the panel carries the ordered list, so the map answers *where* and the list answers *how much*.
That cutoff is a display choice, not a verdict, and it says so.

**Each reading states what was measured, never a verdict**, which means it inverts cleanly when a community is healthy: "no topic here rests on a single person", "every topic here has been presented at least once".
Without that, an ordering always reads as a problem list, because something is always at the top of it.

**Never taught distinguishes what is sitting unused**: material waiting for a speaker reads differently from people who volunteered and were never scheduled, and the tiers already separate the two.

**Least connected replaces the earlier "isolated"**, which was largely re-reporting held-by-one: a topic with one practitioner who practises nothing else is isolated by arithmetic, and that is a fact about the person, not the topic.

## Decided: a link means the same people practise both

Two topics are linked when the same people carry signals in both, and the weight is the plain count of those people.

The alternative was **co-tagged content**: two topics linked when one artifact, topic or talk carries both tags.
Cost is not the discriminator, because both are one self-join over `expertise_signal` on a different column, `user_id` against `(source_type, source_id)`.
The discriminator is how often the claim exists at all.
A co-tagged link only exists where somebody put two tags on one thing, and nothing in the product cultivates that: the tag field has no minimum, no maximum, and a singular placeholder.
Where the habit is absent, that definition does not degrade to a sparse map, it degrades to no map.

The choice also keeps the vocabulary honest.
Calling a group `around kafka`, and reading it aloud as "kafka, and 5 topics practised alongside it", *is* the shared-practitioner claim.
Under co-tagged content both would be wrong, and would have to say "written about alongside it" instead.

**The weakness is real and stays visible rather than being corrected away.**
One broad person manufactures adjacency between topics that are not related: a single engineer who practises Postgres, Prometheus, Kubernetes and cost control links all four.
This is survivable only because the map claims proximity rather than subject, and because the weight is a plain count, so a link of weight one reads as exactly what it is.

**Constraint, not optional.** The link query must apply the same exclusions the practitioner search already does: opt-out, hidden areas, dismissed signals.
An area someone deliberately hid must not reappear as an edge, or the map re-exposes a person who chose not to be seen through the back door of the topology.

**Also declined:** requiring at least two people per link, which would make every edge a statement about the community rather than about an individual, but which empties the map in exactly the small communities that need it most; and discounting a broad person's contribution to each pair, which fixes the false adjacency but replaces "three people practise both" with an abstract number, and the plain count is what lets the reader judge a weak link for themselves.

**What would reopen this:** a community that tags richly, or a deliberate change to cultivate multi-tagging. Co-tagged content is the better claim wherever it exists; it is declined on density, not on meaning.

## Decided: the readings are the feature, the map is what makes them spatial

Working out what this view becomes on a phone, and to a screen reader, turned up something about the feature itself: **almost none of it was ever graph-shaped.**
Neighbourhoods with their members, topics with their practitioner counts, adjacency with its weights, all state perfectly well in a line of text, because "practised alongside: debezium (2), schema-registry (2)" *is* the relationship.
The five coverage readings need no graph at all; they were ranked lists from the moment they stopped being flags, and the map only ever highlighted them.

So the lists are built as the feature: complete, structured, working at any width, and accessible because of how they are built rather than through a parallel rendering that gets made last and tested least.
The map is drawn beside them where there is room.
It is marked decorative to assistive technology, because the list beside it is complete and walking twenty-three circles in spatial order is worse than reading a list, not better.

**The gap that remains is real and is not papered over.**
What the map uniquely carries is the glance: which neighbourhood is large, what sits apart, how the whole thing hangs together.
That is genuinely visual and it is genuinely lost.
The closest honest analogue is a **shape statement** in the same voice the readings already use, "four neighbourhoods, the largest is around testing with 7 topics, two topics share no practitioner with any other".
It is not equivalent to seeing it, and it should not be described as if it were.

**On a phone, the data is reduced rather than the rendering.**
Twenty-three nodes are never drawn at 375px.
Neighbourhoods come first, since four to six of them fit comfortably; tapping one gives its topics; tapping a topic gives its two-hop view, which is bounded by construction and cannot hairball at any community size.
Every level fits because there is less to draw, not because it was drawn smaller.

**Colour is never the only carrier.** Each reading already puts its value in text on the node itself, and the ordered list repeats it.

**The consequence, accepted deliberately:** the map is no longer the headline. The feature is what the community's own activity says about its knowledge, and the map is the version of that you can take in at a glance.

## Decided: the readings belong to expertise, and borrow none of health's words

The readings live in the expertise context, and the reason is not a judgement about scope: they are **not computable anywhere else**.
They run over *canonical* tags, so they depend on merges, aliases, renames and parks, and they must respect opt-out, hidden areas and dismissed signals.
[[docs/product/community-health-and-value]] holds none of that model, and giving it a copy would mean two places deriving expertise from raw activity, which is how they drift.

The split is clean rather than arbitrary, because the two contexts ask different questions of different things over different spans.
Health asks about **the community**, how few people carry it, over a rolling ninety-day window with a trend against the prior one, persisting nothing.
These readings ask about **the knowledge**, which areas rest on one head, over all time, with recency as one reading among them rather than a frame around all of them.

If health ever wants one of these as a dial or a diagnosis finding, the pattern already exists and does not require this item to change: health declares a narrow read-only port in its own package and the owning context implements it, exactly as `ArtifactSignals` is declared in `dev.axonia.health` and implemented in `dev.axonia.knowledge.internal`.
**The seam is recorded, not built.** Nothing in health has to change for this to ship.

**The real collision is the vocabulary, not the ownership.**
Health has already spent *concentration*, on the share of contributions carried by the top few people, and *bus factor*.
The reading named "Concentrated" took the same word for a different subject.
That context's own doc sets the house rule, having fought this once already over *reach*: the second comer renames.

So the pair is **`Held by one`**, exactly one practitioner, and **`Mostly one practitioner`**, the share of the evidence that is one person's.
Explicit, plainly related, and neither borrows a word that already means something else one page over.
*Bus factor* stays out of this context's language entirely.

## Decided: the whole page flips, the way Schedule already does

The two views are **two views of a page**, not one frame with a swapping middle, and the pattern to follow already exists in `SchedulePage`: a `SegmentedControl` in the page header beside the title, the choice read from the URL first, then a sticky preference, then a default, and the two views rendered as independent components.
Schedule even varies its container width per view, which is the same situation here: the map wants room, the search view wants a reading width.

**Search is the default and is untouched.**
The search field, the "include interested" switch, the topic cloud and the practitioner cards stay exactly as they are today, and none of the map's controls exist on that view.

**The reading selector lives in the map view's own panel**, which is what makes it impossible for it to appear over the search view.
It is a **selector, not a filter row**: an earlier attempt used six chips, which implied multi-select for a mutually exclusive choice and stood *Neighbourhoods*, a base rendering, beside five readings as though they were siblings.
One control, one choice, placed directly above the list it produces.

**Search does not belong to the map.**
Asking who knows Kafka and reading the shape of the practice are different jobs, so the map view has no search field.

**The two views join at exactly one point, in one direction.**
Selecting a topic on the map offers "See who knows it", which flips to the search view with that term already set.
That is the whole relationship: no duplicated practitioner list, no shared controls, one deliberate bridge.

*Revised on 2026-10-14:* the map gained its own term box, and its panel previews at most four people for one area, in Search's order, before the bridge to Search.
The full list stays Search's, and the drawing still shows no person.

## Open questions

- **Is "least connected" a reading at all?** Ordering softened the double-counting with held-by-one but did not remove it. The reading may only mean something once filtered to topics with two or more practitioners, at which point it may return nothing in most communities, which would be its answer.
- At what vocabulary size does a map beat the cloud? A community with eight tags gets a worse view, which is why this is an alternative lens and probably not the default until a community has depth.
- Should the layout be stable between visits, and does an unstable one undermine trust in the picture?
- Should the isolated and look-alike readings feed the curation attention list rather than staying a visual coincidence?

## Success signal

Members reach practitioners through topics they did not type, rather than only through searches they already knew how to phrase, and a Member new to a community can describe what the community is about after looking at the page rather than after asking someone.
Secondarily, a Leader sources a session from a topic the coverage lens surfaced, rather than from the same short list.
