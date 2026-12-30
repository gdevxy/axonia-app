# Roadmap: GitHub / GitLab integration

- **Status:** Idea
- **Follows:** [[docs/roadmap/0030-attribution-and-subject]]
- **Paired with:** [[docs/roadmap/0002-events-and-meetings]]
- **Stakeholders:** Member (primary) · Community Organizer (secondary) · Team Lead (tertiary)
- **Theme:** Adoption / enterprise integration
- **Date:** 2026-09-12

## Problem / Opportunity

A community discusses a problem, builds a solution together, and the work disappears into Git history.
axonia captures what was said and who said it, but not the engineering artifacts that resulted.
Organizers can't show the chain from "discussion → PR → shipped feature."

## Why it matters

Engineering communities measure value in code. Surfacing contributions tied to sessions and knowledge items closes the loop: "This refactor was discussed in three sessions, here's the PR."
It also surfaces emerging practice: if every discussion on async patterns leads to PRs, the pattern is proven.

## Sketch

Optional OAuth connection to a GitHub or GitLab org. Members link their accounts; axonia indexes their public contributions (commits, PRs, code reviews) against their profile.
Organizers can tag a session or knowledge item with a repository, and axonia surfaces related activity in that context.
A member's profile shows a contributions timeline: "5 PRs in the last 30 days, 3 tied to sessions."
Community insights include "contributions per discussion" metrics for leaders.

## Open questions

- Does this require deep Git access or is public metadata sufficient? (Public metadata is cheaper and simpler.)
- Privacy: do we show all contributions or let members curate what's visible?
- How do we handle multi-repo organizations?
- Should this surface code review activity (a signal of mentoring) separately from commits?
