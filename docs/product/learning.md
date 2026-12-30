# Product: Learning

- **Status:** Live - members say what they want to learn in each community, see who is open to questions on each area they hold and are told once when someone new opens up, the community reads that demand against who can be asked, and curators, departures, agents and privacy all reach it
- **Context:** `dev.axonia.learning` (backend) · `src/features/learning` (frontend)
- **Roadmap:** [[docs/roadmap/0092-what-i-want-to-learn]]
- **Decision:** [[docs/adr/0048-learning-is-its-own-bounded-context]] · [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]]
- **Updated:** 2026-12-31

## Purpose

axonia knows who can teach, through evidence and through members who said they are open to questions.
This context holds the other side: who wants to learn.
A topic request and its votes say a community wants a talk on something, once, and the demand is spent when the talk is held; nothing else recorded that a member has wanted to get better at observability for a year.
Here a **Member** names, per community, the areas they want to grow in, and that statement stays until they take it back.
A practitioner can then find the people who would value their help, and a **CoP Leader** can see where demand piles up with nobody to meet it.
It is the demand half that later items build on (asking someone who knows, introductions nobody had to arrange).
The one thing it feeds today is the meeting of the two halves: a learner sees who is open to questions on each area they want to learn, and is told once when somebody new opens up on one.

## Ubiquitous language

- **Learning intent** - a member's own statement, in one community, that they want to learn an area.
  It claims a wish, not a level.
  It is never evidence of expertise and never a request for a session.
- **Area** - as in [[docs/product/expertise]]: a canonical tag in one community's vocabulary, whatever spelling a member typed.
- **Learner** - a current, active member of the community who holds an intent on an area.
- **Demand** - for one area in one community, the number of learners, each counted once whatever spelling they used.
- **Supply ("can be asked")** - how many people the expertise context would list for the area: practitioners and people open to questions, after every privacy choice.
  This context reads that number and never recomputes it.
- **Open on an area** - as in [[docs/product/expertise]]: holding a declaration on the area, not paused and not hidden from the community.
  This context reads who is open and never recomputes it.
- **Open to questions notice** - the one in-app message a learner receives when another member of the community declares an area the learner holds: *Open to questions: Lea Moser*, from the community, with the area under it.
- **Wanted here** - the community's list of areas with at least one learner, each with its demand and its supply.
- **The cap** - at most 10 intents per member per community, counted as areas, so two spellings of one area count once.

## Capabilities

- A member can **add an area to learn** in a community they belong to.
  The field suggests the community's areas, with how many people can be asked about each, and the areas other learners already named, and it accepts a new word.
  Adding an area already held, under any spelling, changes nothing and keeps the original date.
  At the cap the field gives way to the count.
  Adding a word the community does not have yet asks first, so a mistyped area does not become a new tag by accident.
- A member can **remove an area** from their own list at any time, under every spelling they held it by, including in an archived community.
- A member sees **their own areas** inside the community's list rather than beside it: each area carries one button that reads *Learn it* or *On my list*, and the page says how many of the 10 they hold.
- A learner is **told once when someone opens up** on an area they hold.
  When a member declares an area in a community, every other current member holding that area on their list there, under any spelling, finds the notice in their notification panel.
  It opens the Expertise search for that area narrowed to the people open on it.
- Anyone who can read the community's expertise sees **Wanted here**: each area with learners, most wanted first, standing between the people who want to learn it and the people who can be asked.
  Up to four learners show their faces, the reader first, and the rest are counted.
  On the other side stand up to four people open to questions on the area, the reader left out, wearing the open ring; opening them runs the Expertise search for that area narrowed to the people open on it.
  Where nobody is open but somebody can be asked, their number stands there and leads to the same search.
  Where nobody can be asked the thread ends loose and the way to *Ask for a talk* on it stands there instead, which is the gap a leader is looking for.
- Opening an area lists **its learners**, earliest first, each with the date they named it, and offers the bridge *See who knows kubernetes* to the Expertise search with the term filled.
  The opened area is part of the page's address, so a link to it opens it.
- On the Expertise search, a **"Who knows X"** result carries one line, *12 want to learn kubernetes*, leading to that area on the Learning page, shown only when somebody does.
- A curator's **delete** of a tag names how many members' areas to learn it removes, beside the content and declarations.
- A member's **agent** can read what a community wants to learn, read who wants an area when its owner granted the roster, and add or remove the member's own areas under their own scope ([[docs/product/agent]]).
- A member's **export** carries their intents with the community each was named in, under their own heading ([[docs/product/privacy]]).

## Model & rules

- **Only the member adds or removes their own.**
  Nobody names an area for anybody else.
  An agent acting through the member's own credential is the member acting, so the agent tools are allowed.
- **An intent belongs to its community.**
  Only a member of the community can add or remove one there, and it counts nowhere else.
- **An intent is read through the community's vocabulary.**
  It is stored as typed and counts toward the area as the community currently names it.
  A merge, move or split changes what it reads as without touching it.
  A curator's rename carries it to the new name, and a rename that folds two spellings a member both held keeps one intent with the earlier date.
  A curator's delete removes it, and the delete confirmation says so first.
- **A word only an intent carries is still part of the vocabulary.**
  It is suggested when adding, and a curator can merge, rename or delete it like any other tag.
- **It never expires.**
  An intent carries its date, and a year-old intent reads as a year-old intent.
  Nothing nudges, mails or asks whether it still holds.
- **It ends in four ways only**: its owner removes it, a curator deletes its area in that community, the member leaves that community, or the member is erased.
  Rejoining restores nothing.
- **Only current, active members count.**
  A learner who left or was deactivated drops out of demand and out of every learners list at once.
- **An archived community takes no new intents.**
  Its Learning page still reads, and a member can still remove what they hold.
- **It is independent of expertise.**
  A member may practise an area and want to learn it too.
  Expertise's opt-out, hidden areas and dismissed signals do not touch intents: the intent is the member's own explicit act, and removing it is the member's control.
- **The notice is told once, at the moment of declaring, and only when others can see the declaration.**
  It reaches each learner at most once per declarer and area, ever, so removing and declaring again tells nobody twice.
  It is never sent to the declarer, never for a declaration made while paused, opted out or on a hidden area, since it would reveal what those controls hide, and such a declaration is not told later.
  An unpause, a curator's merge or rename, and a learner adding the area afterwards send nothing; the learner's list already shows those people.
  A learner who left the community before the notice reached them receives none.
  It is an entry in the panel only, never a mail, so there is no mail preference to set for it.
- **It is named to the community.**
  Whoever can read the community's expertise sees who wants to learn an area and since when, because finding a learner is the reason the statement exists.
  A reader who is not a member sees the demand and no list of their own.
- **It is personal data**: exported with its owner, erased with them, and purged with the organization, under its own category, *What you want to learn*.
  A notice names its declarer, so erasing the declarer takes every notice about them with them, for every learner, including the record that one was once sent.

## Boundaries

- This context **owns the intents, demand, the Wanted here list and the Learning page**.
  It stores nothing about a person but the intent itself; names and avatars come from [[docs/product/identity]].
- **The vocabulary belongs to [[docs/product/expertise]].**
  This context reads the community's areas, the rule for a writable name and the "can be asked" count through what expertise publishes, and takes expertise's vocabulary lock while it writes, so no curator rewrites a name an intent is being stored under.
  Expertise never depends on this context: its curation reaches intents through the same seam it uses for topics, talks and artifacts, which each tag-carrying context implements for its own records ([[docs/adr/0048-learning-is-its-own-bounded-context]]).
- **Who is open belongs to [[docs/product/expertise]].**
  This context reads the people open on each area of a community through what expertise publishes, under the same pause and privacy rules every other reader follows, and listens for expertise's announcement of a new declaration others can see.
  It decides who cares, the learners, and sends the notice through [[docs/product/communication]], which owns how it lands in the panel ([[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]]).
- **Nothing in expertise's evidence reads an intent**: no tier, no mark or ring on the map, no coverage reading, no speaker suggestion, no change to who "who knows X?" lists.
- **Nothing in [[docs/product/events]] reads an intent** either: topic requests and votes stay what they are, no intent is inferred from a vote, and nothing orders the backlog by demand.
- **Membership belongs to [[docs/product/communities-and-membership]].**
  This context asks whether the caller belongs, and when the community announces that a member left, it deletes that member's intents there.
- **Demand is not a health signal.**
  [[docs/product/community-health-and-value]] reads nothing from here.
- The agent tools and their scope are [[docs/product/agent]]'s; each calls the same actions the web does, so membership, the cap and the archived rule run unchanged.
- **[[docs/product/expertise]] reads this context's public list, from the member's own private page, to mark the member's own areas to learn on their own shape.**
  It is the member's own intents shown beside their own practice, never a new reading of demand: no tier, mark or ring anywhere else changes, and expertise's backend still never reads this context.
- **[[docs/product/mentoring]] reads the learners of a community and their areas through what this context publishes,** to show who wants to grow in what on its page; this context never reads mentoring.
- **Not in this context today**: a view of a member's intents across every community, a radar or map overlay of demand across people, notifying a practitioner that somebody wants to learn their area, a mailed notice, and anything else an intent could feed, such as help requests ([[docs/roadmap/0093-ask-someone-who-knows]]), introductions ([[docs/roadmap/0094-introductions-nobody-had-to-arrange]]) or suggested talks.
