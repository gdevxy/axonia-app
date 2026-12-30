# Roadmap: Ask someone who knows

- **Status:** Idea
- **Stakeholders:** Member (primary) · Practitioner being asked (secondary)
- **Theme:** Mentorship & skill growth
- **Date:** 2026-09-24
- **Origin:** comparison with other mentoring and community tools (2026-09-24)
- **Follows:** [[docs/roadmap/0082-skill-and-expertise-inventory]], which deferred the one-to-one help request
- **Paired with:** [[docs/roadmap/0092-what-i-want-to-learn]]

## Problem / Opportunity

"Who knows Kafka?" ends on a list of names, and then the product lets go.
The member has to find the person in Slack or Teams, work out whether they are a stranger who will mind, and write a cold message with no context.
Many never send it, which means the expertise graph answers the question and still does not get anybody helped.
"Open to questions" promises willingness to be asked, and there is nowhere in axonia to do the asking.

## Why it matters

The graph's success signal was always that a member reaches the right practitioner, and today that last step happens off the product, unseen and often not at all.
A request carrying its topic and the evidence that led to the person is less awkward to send and easier to answer.
It is also the most direct thing a sponsor can point at: people who got help from a colleague they had never met.
axonia has the map and is missing the loop.

## Sketch

From a search result or a member's evidence, a member sends a short request about one area to one person.
The person accepts or declines without having to explain, and an accepted request hands both of them over to where they already talk (chat, mail, a calendar slot) rather than to a new inbox inside axonia.
Afterwards the asker may say it helped, which could become informational recognition for the person who helped, never a count.
The open to questions notice's link to the people open on an area ([[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]]) is the hook a request will replace.

## Open questions

- Who may be asked: only people open to questions on that area, or any practitioner, with a way to opt out of requests?
- How is a person protected from being flooded: a cap, a pause, a visible "busy" state?
- Where does the conversation live? A native messenger is a large, different product; a handover to Slack or Teams needs more than today's incoming webhooks.
- Does booking against availability belong here, or is a calendar link enough?
- Does "it helped" feed My impact or the expertise graph, and is that evidence or something new?

## Success signal

Members send requests, most get an answer within days, and askers report that it helped.
