# Roadmap: Someone who has walked this before

- **Status:** Shipped
- **Stakeholders:** Member starting to mentor (primary) · Member who mentored before (secondary, the one listed)
- **Theme:** Mentorship & skill growth
- **Date:** 2026-11-24
- **Origin:** user feedback on the Mentoring page (2026-11), asking to see past mentoring so a new mentor can ask a past mentor for tips; a colleague's follow-up (2026-11-24) that an opt in box would stay unticked
- **Follows:** [[docs/roadmap/0104-a-mentor-who-stays]]
- **Product:** [[docs/product/mentoring]]

## Problem / Opportunity

A member who switches Taking mentees on for the first time has nobody to ask how mentoring is done here.
The people who know are the members who already mentored in the community, and the product forgets them the moment their pairing ends.
[[docs/adr/0062-an-ongoing-pairing-is-seen-by-its-community]] shows who mentors whom only while a pairing is ongoing, and on purpose shows no ended pairing, no history and no count per person.
So the new mentor starts alone, even when two colleagues who did exactly this last spring would gladly share what worked.

## Why it matters

The first pairing is where a mentor decides whether mentoring is for them, and a short conversation with someone who has done it is the cheapest support a community can offer.
It also turns past mentors into a visible layer of the community's craft without making mentoring a contest.
The value is a better first experience and more mentors who stay, a leading indicator, not a measurable business outcome.

## Sketch

Every member who has completed a pairing as mentor in a community is listed there as a past mentor, by default, and can switch themselves off.
A member who has switched Taking mentees on and has no pairing as mentor yet sees those people inside the Taking mentees door, as faces and names with a See all.
Axonia only makes the introduction possible: a face opens the person's profile, and the conversation happens wherever colleagues already talk.
Mentors only: never a mentee's name, never a count, never a ranking, never the pairing itself.

An opt in was the first idea and is set aside.
Hardly anybody would think to tick it: even a question on a card at the top of a journal is easily left unanswered.
A list that relies on people finding a setting stays empty, and an empty door helps nobody.

Default-on is not a full history with mentees, which was also considered and rejected.
[[docs/adr/0062-an-ongoing-pairing-is-seen-by-its-community]] promised that a pairing shows only while ongoing, so a history would publish every ended pairing under a promise it breaks, and its mentees would carry "was mentored" next to their name for good.
A mentor-only list keeps that promise for mentees and lists only the side that gains from being listed.

The same promise still binds mentors whose pairings ended before this ships.
They are asked once, by a notification rather than a card, and listed only on yes, following the Asking pattern of ADR-0062.
A pairing from a proposal sent after this ships says up front, in the proposal and the letter, that its mentor will be listed as a past mentor once it ends.
A Private pairing never makes its mentor a past mentor through that pairing.

## Open questions

- Does the listing carry a hint of experience, such as "Mentored here since March", or only the fact of having mentored here?
- Is switching off per community or per organization, and where does the switch live: beside the Taking mentees door, on My mentoring, or both?
- Is a past mentor told the first time they are listed, so the default is never a surprise?
- When does the door stop showing past mentors: at the first proposal sent, or at the first pairing started?
- What does the door show when nobody is listed yet, and does it then show nothing at all?
- Can a member who mentored before axonia existed be listed, and on what basis?
- What happens to a mentor asked once who never answers: unlisted for good, or asked again later?
- What erasure and export cover, under [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]], and what the Cloud privacy notice must say about being listed after a pairing ends.
- Does a community leader also want a numbers only view of mentoring over time? That is a separate item, since it touches the rule that mentoring sends no signal into community health.

## Success signal

First time mentors say they talked to a past mentor before or during their first pairing.
Fewer first pairings end within their first month, and more first time mentors take a second mentee.
