# Roadmap: A mentor who stays

- **Status:** Shipped
- **Product:** [[docs/product/mentoring]]
- **Decision:** [[docs/adr/0060-mentoring-is-its-own-bounded-context-and-a-journal-is-private-to-two-people]]
- **Stakeholders:** Member as mentee (primary) · Member as mentor (primary) · CoP Leader (secondary) · Leadership / Sponsor in aggregate only (secondary)
- **Theme:** Mentorship & skill growth
- **Date:** 2026-11-16
- **Origin:** a colleague's mockup (`mentorship-mockups.html`, 2026-11), proposing a Mentorship area with mentor and learner directories, a shared journal of topics per mentoring pair, and mentee feedback summarised on My impact
- **Follows:** [[docs/roadmap/0092-what-i-want-to-learn]]
- **Paired with:** [[docs/roadmap/0093-ask-someone-who-knows]] · [[docs/roadmap/0094-introductions-nobody-had-to-arrange]]

## Problem / Opportunity

Axonia can now say who wants to learn an area and who is open to questions on it, and both halves stop at a name.
Mentoring is not one question answered: it is the same two people meeting for months, working through a sequence of topics.
Today that relationship lives nowhere.
A mentee cannot find someone willing to take them on for the long run rather than for one question, a mentor has no shared place to keep what they covered and what is next, and when it ends nothing remains of it, neither for the pair nor as recognition for the mentor.
[[docs/roadmap/0094-introductions-nobody-had-to-arrange]] left open whether structured mentoring belongs in a CoP product at all; this item answers yes, in a light form owned by the pair.

## Why it matters

Mentoring is how a community of practice turns peripheral members into practitioners, and it is the part of a CoP's value that is most invisible: it happens in private calls and leaves no artifact.
For the mentee, a mentor who stays is the strongest reason to stay engaged.
For the mentor, words from the people they coached are the most meaningful recognition the product could carry, and it fits how My impact already frames appreciation: from real people, never a score.
For Leadership, the honest signal is aggregate (how many pairs are active, in which areas the community is growing its own people), a leading indicator and a value story, not a skills-gap figure.

## Sketch

A member can say they are open to mentoring on an area, a stronger and slower form of the existing open to questions, and a mentee or a mentor can propose a pairing from either side.
An accepted pairing becomes a mentoring relationship with a start and an end, and both people share one optional journal of the topics they worked through.
When it ends, or at any point, the mentee may leave the mentor a few words, which reach the mentor's own My impact and nobody else.
It reuses what exists: the mentor side reads Expertise, the mentee side reads Learning, and the feedback lands on My impact, rather than a parallel Mentorship area duplicating all three.

## What the mockup proposes that this item does not keep

- **An AI summary of "strengths" and "improvement areas"** from mentee feedback.
  It turns appreciation into an assessment of a person, which is performance-review territory, collides with "felt, not scored" in [[docs/product/participation-and-recognition]], and is exactly what [[docs/roadmap/0098-cleared-by-the-works-council]] would have to defend.
- **"Experienced mentor" and "Junior mentor" labels.**
  Someone would have to grant or compute them, and ranking willingness is what [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]] rules out; a mentor's evidence already speaks through Expertise.
- **A public list of who is mentored by whom, since when, including ended pairs.**
  Being coached is not something every mentee wants the whole community to read, so ended pairs and any history stay out.
  The journal is private to the pair, and [[docs/adr/0062-an-ongoing-pairing-is-seen-by-its-community]] makes an ongoing pairing visible to its community.
- **A separate Mentorship area with its own Expertise, Learning and My impact tabs.**
  Three of its five tabs restate pages that already exist.

## Open questions

- Per community, like every intent and declaration today, or across the organization, which is where mentoring often actually happens?
- Is "open to mentoring" a new kind of willingness, or a setting on open to questions, and does it carry a capacity (one mentee at a time, a pause)?
- Who may see that a relationship exists: only the pair, the pair and the community's leaders, or whoever the pair chooses?
- Is the journal worth its toil, or does a pair use it for two weeks and stop? Would a start, an end and the areas covered be enough?
- Mentoring and coaching: one thing here, or does coaching (a manager, a role, a goal) belong to HR tools the product should stay out of?
- Does a mentor-of-mentors (a new mentor seeking guidance on mentoring itself), present in the mockup, need anything beyond an area called mentoring?
- What does Leadership see: a count of active pairs per community, and is even that close to naming people in a small community?

## Success signal

Pairs that form keep meeting for more than a month, most mentors who finish a pairing receive words from their mentee, and mentees named in Learning find a mentor without a leader arranging it.
