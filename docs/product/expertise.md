# Product: Expertise graph

- **Status:** Live
- **Context:** `dev.axonia.expertise` (backend) · `src/features/expertise` (frontend)
- **Roadmap:** [[docs/roadmap/0007-expertise-graph]] · [[docs/roadmap/0030-attribution-and-subject]] · [[docs/roadmap/0066-the-shape-of-what-a-community-knows]] · [[docs/roadmap/0082-skill-and-expertise-inventory]] · [[docs/roadmap/0089-a-map-of-contributions]] · [[docs/roadmap/0090-the-areas-a-leader-can-name]] · [[docs/roadmap/0091-the-shape-of-a-practitioner]] · [[docs/roadmap/0092-what-i-want-to-learn]]
- **Decision:** [[docs/adr/0043-a-declaration-is-not-evidence]] · [[docs/adr/0044-a-declaration-is-part-of-the-vocabulary]] · [[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it]] · [[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution]] · [[docs/adr/0048-learning-is-its-own-bounded-context]] · [[docs/adr/0049-a-practitioners-shape-is-shown-only-to-that-practitioner]] · [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]]
- **Updated:** 2026-12-28

## Purpose

A community quietly accumulates a living answer to "who knows what", but it usually lives only in people's heads.
This context turns the consented in-app activity the product already generates into a lightweight, searchable map of *demonstrated* practice: a **Member** can ask "who knows Kafka?" and reach the right practitioner without asking a human, and a **CoP Leader** sourcing the next speaker gets a non-arbitrary shortlist instead of guessing from the same short list.
A member can also declare an area they are open to questions on, so a newcomer with real experience and no activity here yet can still be found; a declaration is shown as such and is never evidence ([[docs/adr/0043-a-declaration-is-not-evidence]]).
That willingness is made visible wherever a face answers a question about an area, so a member can see at a glance who would welcome their question, without it ever passing for knowledge ([[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]]).
Expertise here is always a *suggestion to a human*, never a competence verdict.
The honest value is faster expert-finding and a wider speaker pool, with the people surfaced feeling fairly represented, not scored.

## Ubiquitous language

- **Expertise area** - a topic someone can be a practitioner in, identified by a *tag* (e.g. `kafka`).
  Tags are the vocabulary the whole graph is built on.
- **Signal** - one piece of attributable, demonstrated activity in an area: standing as a speaker on an offered topic, presenting a slot, or contributing an artifact.
  Signals are the evidence; nothing surfaces a person as a practitioner without at least one.
  A signal is attributed to whoever *did* the thing, which is not always whoever typed it in.
- **Subject** - what a piece of activity is *about*, expressed as tags.
  A talk's subject is the backlog topic it was filled from, or, when the talk was never proposed, tags the talk carries itself.
  An artifact carries its own.
  The subject is where the graph learns which areas an activity counts toward: activity with no subject teaches it nothing.
- **Practitioner** - a person surfaced for an expertise area because they have signals in it.
- **Tier** - a plain-language band that rolls up a person's signals in one area: *Practitioner* (has presented on it), *Contributor* (has contributed artifacts but not presented), *Interested* (has offered a topic but not yet demonstrated it).
  The tier is derived from the evidence, never a number or rank.
- **Evidence** - the human-readable account behind a tier: how many sessions hosted, artifacts contributed, topics offered, and the most recent of each named by its actual source (the specific talk, artifact, or topic) and linking back to it in the community it came from.
- **Declaration** - a member's own statement, in one community, that they are open to questions on an area.
  It claims willingness to be asked, not a level, and it is never evidence.
- **Open to questions** - the band a declaration gives a person in an area where they have no evidence, ranked below every evidence tier and listed with them by default.
  Where they do have evidence, it is a marker beside their evidence tier instead.
  Like every tier it is derived, never stored.
  Inside a tier, the people open on the area are listed first; across tiers, nothing moves.
  The topic map draws the same fact as a dashed outline over the area's region, and never as a mark, because nothing happened at a time and there is nothing to open ([[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it]] as amended by [[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution]]).
- **Open on an area** - holding a declaration on the area, under any spelling the community reads as it, while not paused, not opted out and not hiding the area.
  Evidence alone does not make a person open; a practitioner who also declared is.
- **Open ring** - the sign a person open on the area being shown wears around their face: a dashed ring, since a dashed line already means "declared, not proven" here, with a small speech bubble at larger sizes.
  It is shown on search results, the map's "Who knows" preview, the shelf, a learner's own list and the declarer's own preview, and nowhere a face is not answering a question about an area.
- **Ask about** - the invitation a person open on the area carries on a search result, *Ask about kafka*, followed by when they declared it if they also have evidence.
- **Pause** - a member's own switch, *Taking questions*, that steps them back from being asked for a while.
  While paused, their declarations count as absent for everyone but themselves, and nothing is lost: switching back restores them as they were.
- **Canonical tag & alias** - free-text tags are messy, so the graph treats spelling variants as one area.
  An *alias* maps a variant (`apache-kafka`) onto a *canonical* tag (`kafka`); searching or grouping either finds both.
- **Tag vocabulary** - every tag a community produced, whatever carries it: its content, a backlog request, a member's declaration, or an area a member wants to learn, together with the merge and park decisions made about them.
  It belongs to the **community**, not to the organization: two guilds in one organization can call the same thing by different names and curate it differently, and neither can reshape the other's map.
- **Curation** - tending that vocabulary.
  A curator can **merge** tags that mean the same thing into one area (whether or not they look alike, and merging a variant of another area **moves** it), or **split** a variant back apart, **park a look-alike suggestion as "won't do"** when the two tags are legitimately different so it stops resurfacing, and, for a tag that is not merged with anything, **rename** it or **delete** it outright.
  It is an organizer capability by default, and a community may delegate it to members through the *Curate the expertise taxonomy* right of its management policy.
- **Lens versus rewrite** - the two families of curation, which differ in what they touch.
  Merge, split and park are a **lens**: they change how the graph reads the community's tags and never touch the content, which is why they are reversible.
  Rename and delete are a **rewrite**: they change the tag on the content itself (the library artifacts, the proposed topics, the talks) and cannot be undone.
- **Standalone tag** - a tag that is not merged into another and has no variants of its own.
  Only a standalone tag can be renamed or deleted; a merged one must be split first.
- **Fold** - what a rename does when the new name already exists: the two tags become one on the content, permanently.
- **Opt-out / hidden area / dismissed signal** - the controls a Member has over how they appear: leaving the graph entirely, hiding a specific area, or rejecting a single signal as not really about that topic.
- **Topic map** - the community's practice seen as a shape rather than a list.
  Its unit is a **contribution**, not an area: one mark is one signal, with an author, a date, a title and a page to open ([[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution]]).
  Areas are the regions those marks land in, laid out so two areas the same people carry sit near each other.
  An area nobody has practised is on it too, as soon as someone declares it: it is a dashed outline over open water, with no marks inside it, and it never fills in to look practised ([[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it]]).
  No person is ever a mark on it.
- **Terrain and stream** - the two readings of that one set of contributions.
  The *terrain* reads space as adjacency and turns contribution density into landform, as a globe or flat; the *stream* reads space as time, one band per area, painted in that area's neighbourhood accent.
  The terrain's ground is entirely colour: the neighbourhood's accent is the hue and the density is the value, so a region says which neighbourhood it belongs to and how deeply it has been practised at once.
  A neighbourhood settles as one region rather than a scatter: its areas are spaced by the marks they draw and pulled towards their group's own centre, and the flat reading is framed on the land rather than on the plane around it.
  The ground is not displaced by its own height, and the globe is a round world with coastlines rather than a relief model.
  Below the coastline the ground is open water; above it the land climbs from one cast of the region's own colour, through that colour, to another at the summit.
  Which way that climb runs is the theme's: on a dark page the sea is near-black and a summit bleaches towards white, and on a light page both run the other way up, because a near-black ocean on near-white paper reads as a hole cut in it rather than as water.
  The flat reading is drawn unlit and clears to its own deepest water, so its colour is exactly what the ramp says and the plane has no visible edge; the globe keeps a light, which is what makes a sphere read as a sphere, and that light is set so the face turned towards it is the ramp's own colour rather than a fraction of it.
  Switching the page between light and dark repaints the map where it stands, because a reader who changes theme and sees the old map has been told the drawing is not part of the page.
  A mark is ink over that ground rather than more of it: the ground already says which area a mark belongs to, and a mark given its area's own colour is the colour of the thing it stands on.
  Every mark carries a rim in the opposite value, the way every name on the drawing already does, and that rim rather than the choice of ink is what makes it legible: one pair for the whole map, because picked against the ground it inverts between two areas a reader cannot tell apart.
  The coastline is a fixed height rather than a share of the busiest spot, so a given amount of practice draws the same ground whatever else the community has been doing: one contribution is a small island and two together are a hill.
  Neighbouring neighbourhoods are given accents as far apart on the wheel as the palette has to offer, because a reader has to be able to tell a community's regions apart at a glance rather than by a shift of a few degrees of hue.
  Both draw the same marks from the same placement, so they cannot disagree.
- **Name on the drawing** - the words the map carries: a neighbourhood's headline (*AROUND KAFKA*) over its own region, and the name of each area inside it.
  Colour alone says a region exists and cannot say what it is about, so a map with no words on it asks the reader to take the picture on trust.
  Every area is named, including one carried only by declarations: that area is open water with a dashed ring over it, and an unnamed ring around nothing is a circle the reader cannot account for.
  A headline is seated only on ground the marks made, never on such an area.
  A name is dropped rather than moved, shrunk or elided where there is no clear room for it, and headlines take the space first; what a dense picture leaves out comes back as the reader zooms in.
  The names repeat what the panel beside the map already lists in full, so they are drawn for the eye only and are not in the reading order.
- **Face** - the author's picture on a mark, shown only on a presented slot whose attendance was above zero and reached the top quarter of this community's own.
  It belongs to that one contribution, the way a byline does; nothing on the map is sized by, or ordered by, a person's output.
- **Link** - the claim that two areas are carried by the same people, whether practised or declared, weighted by how many.
  It says the two sit near each other in this community; it does not say either is *about* the other.
- **Neighbourhood** - a cluster of areas the same people move between, named after its **anchor** and referred to as *around kafka*.
  A neighbourhood is derived from the links, not declared by anyone, and nobody owns it.
  "Around" claims proximity, not subject: a neighbourhood holding `postgres` is not about Kafka, it sits next to it.
- **Anchor** - the area holding a neighbourhood together: the one with the most link weight to the rest of its own group.
  Deliberately not the largest area, because a bridging area can be big while most of its weight points out of the group.
- **Named area** - a group of areas a curator named, drawn under that name.
  It is the opposite of a neighbourhood on every count: a person made it rather than the links, its name is whatever they wrote rather than its anchor, and it lasts until someone deletes it rather than for one render.
  It claims "a person says these belong together", never "the same people practise these", and the two are never called by the same word.
  Always *named area* in full, because *area* alone already means one canonical tag.
- **Subject strand** - one subject of a community followed across its sessions, with the talks held on it and when the last one was.
  The subjects are the community's named areas in their own order or, while it has named none, the canonical tags its held talks carry most.
  At most fifteen stand on their own, and what falls into none of them is **Everything else**, which appears only when something does.
- **Coverage reading** - one way of re-reading the same map to answer a question about how the community's knowledge is spread: *Concentrated in one person*, *Not yet presented*, *Recently active*.
  A reading orders areas only by something it can measure, so an area with no activity is never ranked and never carries a reading badge; it is not treated as a problem to surface.
  A reading reports what it measured and always shows the value it ordered by; it never returns a verdict.
- **Shape** - one member's own practice in one community, drawn as a radar over that community's groups, private to the member it belongs to ([[docs/adr/0049-a-practitioners-shape-is-shown-only-to-that-practitioner]]).
- **Axis** - one group the map draws, a named area or a detected neighbourhood, or, while the radar stays at twelve axes or fewer, one area the map draws in no group.
  The shape's group axes are exactly the map's own groups, in the map's own order, so the shape and the map can never disagree about what the community's areas are.
  Groups are never capped; only an area in no group loses its axis past twelve.
- **Reach** - the strongest tier the member holds in this community among an axis's areas, computed after the member's own hidden areas, dismissed signals and opt-out, the same exclusions the map already applies.
  Open to questions is not a reach.
- **Mark** - a sign beside an axis's name on the shape: *Open to questions*, when the member holds a declaration on one of its areas, or *Want to learn*, when one of its areas is on the member's own learning list.
  A mark never moves a vertex; only reach draws the polygon.

## Capabilities

- A Member can **see what the community knows as one list of areas**, sized by how many people can be asked about each, and open any of them to see who.
  An area nobody has practised yet is in that list as soon as a member declares it, so a reader never has to guess a word the page does not show.
- A Member can **search "who knows X?"** within a community and get a ranked list of people, each with a tier and a one-line evidence summary, expandable to the underlying activity.
  Inside each tier, people open on the area come first, wearing the open ring and an *Ask about* invitation, with the month they declared beside it when they also have evidence.
  People whose only claim is a declaration come last, each with the line *Declared in Sep, no activity here yet*.
- A Member can **narrow a result** to people who have done the thing in this community, which leaves practitioners and contributors, or to the people open to questions on it.
  Each choice shows how many people it leaves before it is chosen, so a reader can see there is someone to ask without trying it.
  The choice is made on the result, once the question is asked, and it travels in the link so a shared result reads the same.
- A Member who has not typed anything yet sees **who is open to questions** on the Expertise page, under the search field: one card per area at least one person is open on, with up to four ringed faces and how many people there are.
  Areas are ordered by their most recent declaration, an area with a declaration under a week old is marked *New*, four cards show at first and the rest are one action away.
  Opening a card runs the search for that area narrowed to the people open on it.
  The cards give way as soon as a question is typed and come back once it is cleared.
  The section is absent when nobody is open on anything, so a young community shows no empty box.
- A Member can **see exactly how they appear** in the graph as an expertise profile: their standing at a glance (which areas they are a practitioner in versus growing in), their areas grouped by tier, and, for each, the concrete evidence linking back to the talk, artifact, or topic it came from.
  From there they can **opt out entirely, hide an individual area, or dismiss a specific signal** they feel misrepresents them.
  As their profile grows, the same view lets them **search their areas**, apply a community **lens** to filter which areas show (their standing still reflects the whole body of work, not just the filtered view), and narrow further with quick filters for areas with talks, with artifacts, or ones they have hidden.
  They can **sort** by depth, most recent activity, or name, reveal more areas per tier on demand, and open any area to browse its **full proof** history beyond the most recent signals.
- A Member can **see their own expertise inside one community**, on `/communities/:slug/me/expertise`.
  That page reads that community alone: each area's tier, evidence and counts, the full proof history, the declarations and the header's standing all come from what was recorded in that community.
  It offers no community lens, since there is only one community in it.
  The opt-out and the hidden areas stay organization-wide choices, so they read the same on every page.
  `/me/expertise` keeps reading across every community, lens included.
- A Member can **see their own shape in one community**, on their own expertise page, between the header and the toolbar.
  Its axes are that community's groups exactly as the map draws them; each axis reaches the tier the member holds there, or sits at the centre when they hold none, and carries an *Open to questions* or *Want to learn* mark beside its name where either applies.
  It is drawn only for the member it belongs to: no read returns another member's shape, and no view puts two side by side ([[docs/adr/0049-a-practitioners-shape-is-shown-only-to-that-practitioner]]).
  On `/me/expertise` the community lens picks the shape's community; on a community's own page that community always does.
  Search and the quick filters never narrow it, the same rule that leaves the header untouched.
  The section is absent with no community in scope, with an opt-out, with fewer than three axes, with nothing to show, or when the map read fails.
  An area the map draws in no group becomes an axis of its own while the radar stays at twelve axes or fewer.
  Past that, only the groups are axes, and the loose areas the member holds anything in are named on one line under the shape.
  Only where the map has fewer than three groups and the loose areas would not fit does the section say the map does not group the community's areas yet, and draw nothing.
  An area the member wants to learn that the map does not draw carries no axis; it is named on its own line under the shape instead of dropped.
- A Member can **declare the areas they are open to questions on**, picking one of the areas the community already has or typing a new one.
  They declare from their expertise page in a community, or from their profile across all communities by first choosing one of their communities.
  An archived community takes no new declarations, so it is not offered.
  Only a community the member belongs to is offered, so a community's own page offers no add field to a non member, nor in an archived community, and, with nothing else to show there, its empty state instead.
  Under a community lens on the profile across all communities, only that community is offered.
  Declared areas with no evidence sit in their own *Open to questions* lane, each with its date and a Remove control.
  An area declared and also evidenced shows once, in its evidence lane, with a marker that removes the declaration.
  The profile across all communities lists the same declared areas under the community lens and can remove them.
  A declared area the member has hidden can be shown again from its own row.
  Beside the add field, an *As others see it* preview shows the member's own search card, ring and invitation included, as they add and remove areas.
- A Member can **pause taking questions** from the same pages, and switch back at any time.
  Paused, the ring disappears from their face everywhere, the preview says so, and every declaration stays where it was.
- A Member who does not yet have the word can **read the community's expertise as a map instead of a search box**.
  The Expertise page flips whole between two views: Search, which answers "who knows X?" and remains what a member lands on, and Map, which draws the areas and the links between them so what sits next to what is visible without knowing a term first.
  The choice sticks, so a member who prefers one view keeps it.
  The map draws the community's contributions rather than a summary of them, so it is as dense as the practice is, and any mark can be opened to the talk, artifact, topic or action item it records.
  It offers two readings: a terrain, toggled between a globe and a flat plane, and a stream over time that names the two ends of the window it covers.
  It draws every area the community knows, not only the ones it has practised: an area carried only by declarations is a dashed outline over empty ground, and an area with people open to questions on it carries that outline whether or not it is also practised ([[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it]]).
  A well-attended talk carries its presenter's face; nothing else does, and the face belongs to its mark: when the mark is set back, so is the face.
  Zoom carries a mark back over the size at which its real icon survives, on the wheel and on two buttons, and every reading zooms, the stream included.
  The globe turns under a drag, so the hemisphere it hides is somewhere to go and look rather than a limitation to explain; the flat reading and the stream have no far side, and a drag carries the frame across what the zoom has left outside it.
  Changing the reading or the projection puts the camera back at rest, because where a reader turned or carried the frame to is a fact about the picture they just left.
  A mark is picked by aiming near it rather than by hitting it, so two marks a few pixels apart are both reachable; the keyboard still reaches whichever of them a whole undisturbed target fits over.
  Whatever the panel beside the map is pointing at is picked out on the drawing itself: the areas a coverage reading listed, or the one area a reader chose, keep their colour while the rest of the map is set back.
  Set back, not erased - the reader still has to see that there is ground there, only that it is not what the panel is about - and when the panel is pointing at nothing in particular the whole map is at full strength.
  A term typed into the map's own box picks things out the same way, and it is the one question the panel beside the map cannot answer: an area whose name matches lights its whole ground, and a contribution whose title or author matches lights that one mark even where the ground it stands on stays dim.
  The answer arrives as an **echo**: from wherever the answers are, rings spread across the ground, the rest of the map is set back behind them, and each matching mark flares once as the first ring reaches it.
  Every echo starts where an answer is - a matched area drops one from its lit mark nearest its centre, and contributions matched by title or author drop one per area they stand on - so a single area echoes across the whole map, and scattered matches fall like rain, the area with the most matches first.
  A drop is always a mark, so on the stream an echo starts on its band, and its rings are drawn only where the bands are.
  The echo is only the path into the answer, never a different answer: once it settles the map is exactly the picked-out picture, and it plays the same on the globe, the flat plane and the stream.
  It plays on a settled term, never per keystroke; a refined term starts from the picture already on screen; clearing the term, or a reader who prefers reduced motion, gets a short fade with no rings; and changing the reading, the projection or the theme mid-echo draws the settled answer at once.
  A term answers instead of the reading rather than alongside it, because intersected the two go empty the moment a reader searches inside a reading of three areas, and the map they were reading blanks under them.
  What it found is counted beside the box, areas and contributions apart, and a term that matched nothing leaves the map exactly as it was and says so in words: a drawing dimmed end to end cannot say "nothing matched", it can only look broken.
  The drawing takes a share of the viewport's height and the width the readings panel leaves, rather than a fixed box: a map of a few thousand marks is a territory only if it is given room to be one.
  Past 5,000 contributions the map draws the most recent ones and says so: it is then a window on recent history rather than the whole record, and the counts beside it still cover everything.
  The readings stand beside the map only on a screen wide enough to give the drawing real room; narrower, the map comes first with the readings under it, and on a phone the readings come first and the map follows under them, a shorter box the width of the screen: the answer is on screen on arrival, and the picture is one scroll away rather than out of reach.
  While the two are stacked, what a term answers is listed under the drawing, below the box it was typed in, and the readings never move while a term is typed.
  A mark opens on a tap, two fingers pinch the picture in and out, and one finger turns the globe or carries a zoomed map.
  Where the picture has nowhere to go, the flat reading or the stream at rest, a vertical swipe on it scrolls the page instead.
  The map needs WebGL. Without it the readings stand alone, and they carry every fact it shows.
- On the map a Member can **see the community's neighbourhoods**, each named after its anchor and sized, or **re-read the same areas through a coverage reading**: which areas rest on one person, which have material but were never presented, and which are most recently active.
  Either way the drawing answers: a neighbourhood's headline stands over its own region, and choosing a reading or an area picks that ground out of the rest.
  Where a curator named areas, those claim their tags first and are drawn under their own names, and detection groups only what they left unclaimed; the panel states the split, *4 named areas, 3 detected*, and a named area's headline sits on a pill while a neighbourhood's stays in tracked capitals on the ground, so a leader's name never passes for a derived one; naming an area leaves every other group its colour.
  Every reading counts only activity, so an area carried only by declarations never occupies a row or carries a reading badge; its dashed ring still shows on the map regardless, since the ring and the reading answer different questions.
  The panel says so in as many words, because unsaid, a ringed area's absence from every reading reads as missing data rather than as the rule, and a ring with nothing inside it reads as a drawing fault.
  Having chosen an area, the reader can go back: the area's page carries one way out, to the neighbourhood summary, and choosing any reading clears the selection with it.
  Every reading opens with a statement of what it measured and lists the areas with the value it ordered by, so the reader judges rather than the product.
- Selecting a mark on the map draws that mark in the community's own accent and opens the contribution in a strip below: what it was, who made it, when, which area it belongs to, and a link to the thing itself, the same link the evidence list uses.
  The cue is the mark itself rather than a ring around it, because a ring is drawn over a target and a crowded area is given no target to draw it over: a click on the very ground dense enough to want a selection showed nothing at all.
  It keeps the rim every other mark wears against the ground, chosen against the accent rather than copied from the theme, since an accent is one hue for both themes and most of the palette is dark.
- Selecting an area on the map shows how many practise it and how many are open to questions on it, **what it sits alongside** - each neighbouring area with the number of people who carry both - and which neighbourhood it sits in, and offers the one bridge back to Search: *See who knows kafka*, which flips the page with the term already filled in.
- Beside the map, **"Who knows kafka"** previews the people Search would list for one area: at most four, in Search's own order and with Search's own tier and evidence line, the people open on it wearing the ring, then *Open in Search* for the full list.
  It appears for a chosen area, and for a term that matched exactly one area, where it asks about that area's own tag rather than the typed text, so it answers the question the map shows; it arrives once the echo has crossed about half the map, and at once for an area with nothing drawn, which fades rather than echoes.
  A term that matched several areas lists no people: it names the matched areas, the first eight and then how many more, and choosing one sets the map and the preview on it, so nobody is ranked across areas and no merged list exists.
  A term that matched only contributions, a failed lookup or an empty answer shows no preview; the map's own answer stands without it.
  The drawing itself never shows a person: it lights contributions, and the people stay in the panel ([[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution]]).
- A Leader planning a session gets **suggested practitioners for a topic's tags**, surfaced on a request that still has no speaker.
  A suggestion is never applied on its own: one click by the Leader makes that person the topic's speaker, which turns the request into an offer in [[docs/product/events]].
- Any tag field in a community can **ask which tags already exist** as the text is typed, and is told which existing tags match and whether the text names one.
  The answer reads the same visible vocabulary as the agent's tag list, so a tag carried only by hidden declarations is never suggested.
  It is open to anyone who can read the community, member or not.
  Declaring an area the community has no tag for yet asks first, the same confirmation every tag field shows.
- Whoever the community allows to curate (an organizer, or a member where the management policy opens curation) can **curate the tag vocabulary**: review suggested look-alike pairs, **merge any tags that mean the same thing** by dragging one tag card onto another or by multi-selecting several into a chosen surviving name, or split a previous merge.
  Each suggested pair also carries a third verdict, **"Not a match"**, which parks the pair as "won't do" so a genuinely-distinct pair (Spring versus Spring Boot) stops reappearing on the attention list; the park is permanent and reversible only through the undo toast or by later merging the two tags.
  The attention list therefore trends toward empty as a community is tended, instead of accumulating settled non-issues.
  The selection bar spells out the direction ("merge X → survivor") and, for a pair, offers a one-click swap of which name survives.
  These actions are reversible and apply immediately with an undo toast rather than a confirmation dialog, so grouping tags stays low-stakes: selection is the keyboard and touch path, drag is a mouse shortcut, and the two never run at once.
- The same curator can **name an area and place tags in it**, which changes how the map groups and names what it draws and nothing else.
  A tag sits in at most one named area; placing one that another named area holds says which it would leave, and moves it only on confirmation.
  An empty Curation panel offers to start from a group the map already detected, pre-filled with its members.
  Deleting a named area is asked first, and its tags go back to being grouped automatically: that is the whole of the revert, and there is no switch that suspends every named area at once.
  Nothing asks a curator to place every tag, and nothing counts the ones left out: the unclaimed remainder is the default, not an unfinished job.
- The same curator can **rename a tag or delete it**, and unlike grouping, these reach the content.
  Renaming `kafak` to `kafka` changes the chip on every library artifact, proposed topic and talk in the community, and the library's search follows; if `kafka` already exists the two fold into one, permanently.
  Deleting strips the tag off that content and drops it from the graph.
  Both also reach the members' declarations of that area in the community, the areas members want to learn there ([[docs/product/learning]]), and its place in a named area: a rename carries it, a delete takes it out, and a named area emptied that way stays until a person deletes it.
  Because the community's own work is being rewritten, each is confirmed first (the delete confirmation names exactly how much content carries the tag, and how many members' declarations and areas to learn go with it), and neither offers an undo, because there is none to honestly offer.
  A tag that is merged with others cannot be renamed or deleted until it is split apart, so a curator is never asked what should happen to variants they did not think about.
- An agent acting for a curator can do all of this through the agent surface ([[docs/product/agent]]), under the same curation right: read the vocabulary, the suggested pairs and the named areas, merge, split, rename, park a pair, and build named areas several tags at a time.
  Where the web asks before moving a tag out of another named area, the agent is told afterwards which tags moved and from where.
- The graph **stays current automatically** as people offer topics, present, and contribute artifacts, and as a contributor is corrected, and was **populated from existing community history** when the feature went live, so it is useful from day one rather than starting empty.
- Anyone who can read a community's schedule can follow its **subject strands**: every held session, every past one still awaiting an answer and every planned one already stored, each with how many of its talks ran through each subject.
  It names no person, and only held talks count towards a subject.
  The page counts the sessions held, and beside them the past ones nobody has closed yet.
  A session counts as planned until it is over, by the rule the lobby's next session follows: once its duration has run, or at the end of its date when it has no time.
  Each session carries the zone of its series, as the schedule does, so both date it on the same day.
- A community's **carried-in history counts too**.
  When a community brings the sessions it held before axonia in from the tool it practised in, the graph learns from them like any other activity: the people who actually gave those talks become practitioners in their subjects, and the people whose material was kept become contributors.
  The organizer who did the carrying earns nothing for the entry work.
  A years-long back catalogue therefore arrives as a populated map of who knows what, rather than as one person's inflated profile.

## Model & rules

- **Only demonstrated practice counts as evidence.**
  The signals are: being a speaker on an offered topic (a willingness-to-teach signal, credited to each of its speakers and not to whoever proposed it), presenting a slot (the strongest, "can teach it"), and contributing an artifact.
  Votes, attendance, *requests* to learn a topic, and the areas members say they want to learn are deliberately excluded: they reflect interest or demand, not expertise.
- **A talk's subject is the topic it was filled from.**
  **A talk that was never proposed carries its own subject.**
  A talk pulled from the backlog takes the topic's tags and stays live-linked to it, so what the topic is about is what the talk is about.
  A talk nobody proposed, one carried in from a community's history or one somebody signed up to present without a backlog proposal first, says for itself what it is about.
  A talk has a topic or its own tags, never both: offering both is refused rather than quietly resolved, because a second subject nobody chose between is how the graph learns the wrong thing.
  An artifact still carries its own tags.
  So each activity still has exactly one intentional place that says what it is about, and that place is not always the backlog.
- **Credit follows the work, not the keyboard.**
  A signal belongs to the person who gave the talk, will present the offered topic, or produced the artifact, even when somebody else is the one recording it.
  While a topic is on the backlog, its evidence follows its speakers as they come and go, so a request that gains a speaker credits that speaker, and an offer that loses its last one credits nobody.
  Once it is scheduled, the topic keeps the evidence it had, and the slot's own evidence follows who presents it.
  Recording an act as somebody else's is for whoever the community allows.
  Naming another member as a topic's proposer is an organizer's act; naming a topic's speakers follows the same rights as naming a talk's presenters.
  Naming a talk's presenters takes schedule-management rights, which organizers always hold and members hold where the community opens them; a talk's own presenter or proposer may also add a presenter to it.
  Naming another member as an artifact's contributor, at capture or afterwards, takes the *Credit contributions* right.
  A person who cannot be identified beyond doubt is never guessed at.
  When an artifact's contributor is corrected, its signals move to the corrected person; a signal the previous contributor dismissed stays theirs and cannot hide the new one.
  This is what lets a community carry its history in without the migrating organizer accreting an expertise they never demonstrated.
- **Where an activity happened does not change what it counts for.**
  Presenting makes a Practitioner, contributing an artifact makes only a Contributor, and offering a topic registers interest, whether the activity was born here or carried in.
  A talk given three years ago in the tool a community used before axonia makes its speaker a Practitioner exactly as one given here this month does; a community's own history is not a lesser class of evidence.
- **A signal is dated by the activity, never by when it was recorded or last edited.**
  A talk in a held session carries the date the session was held, and follows it if that date is corrected.
  A talk in a session nobody has confirmed as held carries the date it was first added, so nothing is ever dated ahead of today for being planned.
  An artifact carries the date it was added, or the date of the earliest held session it is linked to when that is older, so slides brought in years later still stand beside their talk.
  Its date in the library stays the day it was added.
  A proposed topic carries the date it was proposed, and an action item the date it was closed.
  Changing tags, presenters or a contributor, and curating the vocabulary, never move a date.
- **A person appears as a practitioner only with real evidence, and as open to questions only by their own word.**
  No one is surfaced for a topic they have merely voted on or attended.
  A declaration puts a person in "who knows X?" search below every evidence tier; it gives way to evidence the moment evidence exists in that community.
  It never reaches the coverage readings or speaker suggestions, and it never becomes a signal ([[docs/adr/0043-a-declaration-is-not-evidence]]).
- **Willingness orders people only inside a tier.**
  Among people with the same tier, the ones open on the area come first, because they share the same evidence and one of them asked to be asked.
  Willingness never lifts anybody across a tier, and speaker suggestions ignore it entirely, since a suggestion puts somebody in front of a room ([[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]]).
  Nothing ranks people by willingness or popularity on its own: the shelf orders areas, and nothing counts how often anybody was asked.
- **A paused member is absent everywhere but their own pages.**
  Search, the shelf, the narrowing, the map's outlines and declared-only areas, the "can be asked" counts, curation's counts, the learning list and the agent's reads all treat their declarations as absent, so no two numbers on one screen can disagree.
  A person whose only claim is a declaration drops out of search while paused, and an area carried only by paused declarations leaves the map until they return.
  The rule is applied once, in the read every one of those surfaces shares, rather than surface by surface.
  A pause is the member's across every community of the organization, and like opt-out it is personal data, exported, erased and purged with them.
  It does count toward an area's place in the community's list, because that list answers who can be asked rather than what has been proven ([[docs/adr/0044-a-declaration-is-part-of-the-vocabulary]]).
  It does reach the topic map, but only as a dashed outline: an area's marks are its contributions alone, so a declaration can never inflate an area into looking practised ([[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it]]).
- **A declaration belongs to its community and its owner.**
  Only the member makes or removes their own.
  A member declares at most 20 areas per community, counted as areas, so two spellings of one area count once.
  A declaration carries its date and never expires.
  It ends when its owner removes it, when a curator deletes its area in that community, when the member leaves that community, or when the member is erased; rejoining restores nothing.
  Only a current member of the community is ever found open to questions there.
  It is personal data: part of the member's export, and erased and purged with them.
- **A declaration follows the community's vocabulary.**
  It is read through the community's merges, so declaring any spelling of an area declares the area, and a merge, move or split changes what it reads as without touching it.
  A curator's rename carries it to the new name.
  A tag carried only by declarations is part of the community's vocabulary like any other: it is suggested when declaring, it can be merged, split, renamed or deleted, and a near-duplicate of it is offered for merging.
  A delete names the declarations it removes alongside the content it strips.
- **Every tag any context carries is curatable.**
  The vocabulary is the signals, the declarations, and every tag the other contexts' records carry in the community: artifacts, topics (backlog requests included, which are never signals), talks, and the areas members want to learn.
  So a word only a backlog request or a learning intent carries is still a name a curator can see, merge, rename or delete, and a rename can never change a word the curator could not see.
- **Tiers are explainable, not scored.**
  A tier is a deterministic roll-up of the same evidence the drill-down shows; the graph never displays a numeric competence score or a people-leaderboard.
- **A shape is self-only and tier-only.**
  It is drawn for the member it belongs to and for nobody else, and it draws no depth within a tier and no breadth within a group, because either is a count in all but name.
  A declaration and a learning intent reach it only as a mark beside an axis's name, never as a vertex; the polygon carries tiers earned through evidence alone ([[docs/adr/0049-a-practitioners-shape-is-shown-only-to-that-practitioner]]).
  A shape holding marks only says that nothing is drawn yet and what would draw it, so an empty polygon never reads as broken.
  Its reach is computed after the same visibility controls the map applies, which is not the tier the member's own evidence lane shows, since that lane deliberately counts every recorded signal including a hidden one; the two numbers can differ for the same area and both are correct for what each answers.
- **People are visible by default but always in control.**
  Because the graph reflects factual activity, members appear without opting in, but an opt-out hides them entirely, a hidden area removes one topic, and a dismissed signal drops one piece of evidence, all respected wherever the graph is read, for evidence and declarations alike.
  A pause reaches declarations only: a paused practitioner keeps their evidence tier and loses only the ring.
  A hidden area names the area as the community reads it, so hiding `kafka` hides every spelling that community merges into it.
  Hiding is organization-wide, so a curator's merge in one community can widen what a member's hide covers in another; it errs private, and the member sees the area hidden and can show it again.
- **A tag has one name, everywhere.**
  Whatever spelling a person types, a tag is stored in one normalized form, and the library, the backlog, the schedule and the graph all hold that same form.
  A vocabulary can only be tended if there is one thing to tend: when the graph called a tag `spring-boot` and the library called it `Spring Boot`, curating the first left the second untouched.
- **Genuine synonyms are unified only by a human.**
  Look-alike pairs are suggested, never merged automatically, and only someone the community lets curate can act.
  A merge is reversible and never rewrites the original tags; a rename or a delete does rewrite them, and is not reversible.
- **A community's vocabulary is its own.**
  Curation decisions apply to the community they were made in and reach no further.
  A curator's authority comes from a grant in one community, so it ends at that community's content and declarations: a guild can rename a tag on its own artifacts and talks and leave another guild's untouched, even where both use the same word.
  For a single-community organization the distinction does not arise, which is exactly why it must be drawn for the ones with many.
- **A curator sees the vocabulary, a reader sees the people.**
  The community's list of areas answers who can be asked, so an area whose every carrier opted out, hid it or left is absent from it.
  Curation works on the vocabulary instead, which is every name the community produced whoever carries it, because a name no reader can reach is exactly the name a curator still has to be able to merge, rename or delete.
  A name only paused declarations carry is therefore still on the curation page, and the count beside it treats those declarers as absent like every other count.
- **A member's privacy choices survive curation.**
  An area someone hid stays hidden, and a signal they dismissed stays dismissed, through a rename, merge, move or split of that area, whether their tie to it is evidence or a declaration.
  A delete removes the area, and with it the hides and dismissals that no longer have anything to apply to.
  Tending the vocabulary must never quietly re-expose a person who chose not to be seen.
- **The map is a projection, and it respects the same choices the lists do.**
  It records nothing of its own: it adds no signal type, changes no attribution, and touches no other context's content.
  Every visibility control is applied before the shape is drawn, to the nodes *and* to the links: an area someone hid is absent from the map entirely, and it cannot reappear as a line between two other areas.
  Re-exposing a person through the topology rather than through a list would be the same breach, so it is closed in the same place.
- **A reading reports, it never judges.**
  Two of the three open with a statement that flips cleanly when a community has nothing to flag: *Concentrated in one person* leads with *3 of 19 areas rest on a single person* and falls back to naming the single most concentrated area when none does; *Not yet presented* lists the backlog and falls back to *every area with activity has been presented* when it is empty.
  *Recently active* is a plain ordering with no equivalent fallback, because recency is not a problem to invert.
  None of them applies a threshold, because showing the value is what removes the need for one: an area with two signals against one is 67% by arithmetic, and rendered as *67% of 3* it is dismissed at a glance without the product ever having decided it mattered.
  Every reading orders only what it can measure, so an area with no activity at all is skipped rather than ranked last: it is not a problem to surface, just a question the reading cannot answer.
- **No person is a node, and no reading is a ranking of people.**
  The map's shape is areas and their proximity.
  A person's name appears only as the trailing attribution on a reading's row, never as a point on the map with a degree, which is the same rule that keeps the graph from becoming a people-leaderboard.
- **A neighbourhood is named only when the evidence supports one.**
  Below a minimum vocabulary, or when the clustering degenerates into one blob or all singletons, no groups are drawn and none are named.
  The map still works, because the layout already places related areas near each other; it simply stops claiming where the boundaries are.
  That minimum counts a declared area exactly as it counts a practised one, so a community can turn its map on entirely from willingness, before any practice is recorded.
- **A named area groups, it does not invent practice.**
  Link weights stay the count of people who practise both, the ground stays the contributions, and the coverage readings stay evidence; a curator reorganises the picture and never edits the facts it is drawn from.
  A named area holds canonical tags, so a merge performed after a tag was placed still lands on the canonical the map draws, and a tag with nothing on the map is shown in the panel but has no ground to stand on.
- **A talk runs through exactly one subject strand.**
  It is the named area that matches most of the talk's tags, and the earlier area on a tie; a talk matching none is on Everything else.
  Tags fold onto their canonicals first, and a tag belongs to the same named area here as on the map.
  The read carries the tags of each subject and their spellings, so anything else with tags is placed by the same rule.
  Unlike the map, the strands read the talk history itself, so re-tagging a topic moves its talks at once and a talk without a known presenter still counts.
- **The graph learns a talk's subject when the talk is written, and re-tagging a topic is not by itself a re-attribution.**
  A talk filled from a topic reads its subject from that topic, so correcting the topic's tags does correct what the talk is about.
  But the graph learned that talk's subject when the talk was last written, and re-learns it only when the talk is written again.
  Between those two moments a re-tagged topic is true of the talk and not yet true of the graph.
  This is a known limit, named here so nobody mistakes fixing a topic's tags for moving a presenter's expertise.

## Boundaries

- This context **owns the expertise map, its vocabulary and the declarations**: the signals projection, the canonical-tag and alias model, tier and evidence derivation, the visibility controls, and every member's declared areas.
  It does **not** own the underlying activity: topics and slots belong to [[docs/product/events]], artifacts and whose contribution each one is to [[docs/product/knowledge-capture-and-discovery]], and peer appreciation to [[docs/product/participation-and-recognition]].
  For evidence it *consumes* what those contexts publish and builds its own read-only view, so a contributor corrected in knowledge moves the signals here without this context deciding anything about credit.
  Declarations are the exception: they are this context's own records, written only by their owner.
  **Curation is the one place the arrow reverses**: a rename or a delete is a decision about the vocabulary, and a vocabulary nobody can correct on the content is not owned at all, so those two verbs ask the owning contexts to rewrite their own tags.
  Each context still rewrites only its own content, and neither depends on this one to do it.
  The same seam also tells curation every tag each context carries, which is how the vocabulary includes words no signal or declaration carries.
- **This context publishes its vocabulary to any context that keeps records named in it.**
  That read is narrow: a community's areas (reading a tag as its canonical area, and listing an area's spellings), how many people can be asked about each area, the rule for a name a record may be stored under, and the vocabulary lock, which curation takes exclusively and a writer of tagged records takes shared, so an add never canonicalizes against names a curator is rewriting.
  Declarations take the same lock, so there is one lock with one owner.
  It also publishes who is open on each area of a community, and announces each declaration others can see at the moment it is made; a declaration held back by a pause, an opt-out or a hidden area is never announced.
  [[docs/product/learning]] is its consumer today, reading the people open on each area for a learner's list and telling learners about a new declaration, and this context never depends on it back ([[docs/adr/0048-learning-is-its-own-bounded-context]]).
- **The shape is assembled from three existing reads, not a new one.**
  It draws from the member's own self view, the community's map, and, for the want-to-learn mark, [[docs/product/learning]]'s own public read of the member's own list.
  No new backend read of another member's data exists to support it, and this context's backend still never reads learning ([[docs/adr/0049-a-practitioners-shape-is-shown-only-to-that-practitioner]]).
- **Membership, and who may curate, belong to [[docs/product/communities-and-membership]].**
  This context asks the community whether the caller belongs and whether they may curate, and never decides either itself.
  When the community announces that a member left, this context deletes that member's declarations there.
  The *Curate the expertise taxonomy* and *Credit contributions* switches are the community's; this context enforces only the first.
- **The coverage readings belong here, not to community health.**
  They are computed over canonical tags and must respect opt-out, hidden areas and dismissed signals, and this is the only context that holds all three, so this is the only context that can compute them honestly.
  They borrow none of health's words: *bus factor* is that context's language, which is why the reading is called *Concentrated in one person* rather than borrowing it.
  If health later wants a dial or a diagnosis from this shape, it asks this context through a narrow read-only seam; nothing in [[docs/product/community-health-and-value]] changes for the map to exist.
- People's names, avatars, and teams are **resolved from identity** ([[docs/product/identity]]), not stored here.
- Tagging of topics **and of talks** lives in the **events** experience; tagging of artifacts in **knowledge**.
  Those contexts decide what a piece of content is about; this context is the only place that vocabulary is *curated*.
  Because a tag has one name everywhere, a curator's rename or delete is visible in the library and the backlog too, not only in the graph.
- The graph is built **only from activity the product records**, including the history a community carries in, which becomes recorded activity like any other.
  Deriving expertise from external chat (Teams, Slack), which the product never records, is a separate, deferred bet, not part of this context today.
- Who *wants* to learn an area is [[docs/product/learning]]'s, not this context's: an area to learn is never evidence, reaches no tier, map, reading or suggestion here, and is only ever curated here like any other word.
  This context supplies the "can be asked" count learning reads demand against, and a "Who knows X" result carries learning's one line saying how many want to learn it.
  Telling a learner that somebody opened up on their area is learning's message, sent through [[docs/product/communication]]; this context only announces the declaration.
  A one-to-one request for help from a person open to questions is out of scope ([[docs/roadmap/0093-ask-someone-who-knows]]).
- **[[docs/product/mentoring]] reads who is open on an area through what this context publishes.**
  It ignores the questions pause, since a mentor's availability is mentoring's own switch, and still respects opt-out and hidden areas; this context never reads mentoring.
