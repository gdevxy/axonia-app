# Roadmap: A limit nobody could see, and a role nobody could read

- **Status:** Shipped
- **Stakeholders:** Delegated role administrator (primary, the one who met the privilege ceiling only by being refused) · Member (primary, the one with no way to learn what they hold) · Owner (secondary, who holds the whole applicable catalog and therefore sees none of the locks)
- **Theme:** Enterprise / platform (access)
- **Date:** 2026-09-12

## How this item is recorded

This one had no opportunity brief written ahead of the work.
The design was written, reviewed and shipped in one pass without anyone first opening a roadmap file for it.
So this entry records what shipped rather than framing what was proposed, and it is written after the fact, in the past tense, because that is what is true of it.

It is not an epic.
It closes three gaps in governance already shipped under [[docs/roadmap/0006-enterprise-foundation]], and it proposes nothing further.

## Problem / Opportunity

Two questions about authority that the product could not answer, and one rule that measured the wrong thing.

**Which role does a person hold?**
Effective roles existed in exactly one place, the admin Users roster, behind the right to read members.
A plain member had no way to learn their own role, and an Owner had to open the admin console and look themselves up.

**What may an administrator change here?**
The privilege ceiling, the rule that holds every act moving authority to the authority the actor already has, was enforced on the server in every place it belongs and rendered in none of them.
Every permission switch was drawn live, every role picker listed every role, and duplicate and delete were offered on roles that would refuse both.
The answer to "may this be changed" was discovered by being refused, and the refusal named raw permission codes.

**What does an edit actually move?**
Saving a role passed the whole resulting permission set where the guard expects only what the edit added.
A role granting anything past the editor's reach was therefore frozen whole, and the refusal named a permission the editor had never touched.
That contradicted the guard's own documented rule, and no test covered it.

## Why it matters

The first gap makes the product feel closed to the person using it.
Someone who cannot read their own role cannot tell a capability they lack from a page that is broken, and the one surface that knew the answer was the one surface they had no right to open.

The second is worse than a missing feature, because the enforcement was already correct.
A console that offers an act it will refuse has spent the administrator's attention to teach nothing, and delegated administration is exactly the case it fails: an Owner never meets the ceiling at all, so the defect was invisible to whoever would have reported it.

The third was a live bug with a plausible support story: an administrator editing a role they were entitled to edit, refused over a permission they never touched.

## What shipped

**The rule, narrowed.**
An edit is measured only on the permissions it genuinely adds and genuinely removes.
A permission left untouched is measured neither way.
Creating and deleting a role already passed the right lists and did not change.
The consequence for the surface is that a permission switch stands alone: it moves if and only if the actor holds that exact permission, with no role-level reasoning involved.

**The role, on the profile.**
The caller's own role names are served alongside the permissions they already got, ungated, because reading one's own role is baseline rather than a grantable capability.
They are named on the account profile, on the row of the Organization they are held in, so the scope needs no explaining.
The role's name and nothing else: no provenance, no capability list, both considered and cut, because anyone who needs to know what a role grants has the Roles section.
The active Organization alone, because answering for the others would mean reading across the isolation boundary access exists to refuse.
An enterprise Member holds no binding, so the answer is empty and the profile names the baseline itself rather than the server asserting a binding that does not exist.

**The ceiling, stated before it is met.**
Every surface where the rule bites now says what lies past the limit while the limit is still unmet: a locked capability row, a line counting how many capabilities are locked, a role listed but unchoosable in a picker, and duplicate, delete, grant, revoke, bind, unbind and release refusing in place.
A control past the limit is disabled and present, never removed, because a missing control leaves the reader unable to tell an act they may not perform from one the product does not offer.
Renaming a role is deliberately untouched: it moves no permission and changes nobody's reach.
Hiding what lies past the limit was considered and rejected, because a role granting a capability the reader cannot hold would then render as though it granted nothing, which misreports what roles **are** in order to describe what the reader may **do**.

## Known open edges

- **The locked count is a fact about the account, not the open role.**
  It counts the applicable catalog the page draws, so it does not move as roles are opened.
  That is the honest reading of the question it answers, and it does mean the line says nothing about the role in front of the reader.
- **A capability enforced but absent from the roles surface is still absent.**
  `community:create` is enforced, held by every seeded Owner, and not offered in the matrix, so a role blocked only by it reads as blocked with nothing on the page explaining which capability did it.
  Closing that means the capability reaching the matrix, which this work explicitly did not do.
- **Role across Organizations is unanswered.**
  Every row but the active one carries nothing, and a cross-Organization answer needs a read path across the isolation boundary that deserves its own decision.

## Success signal

A delegated role administrator opens a role that reaches past their own authority and can tell, without pressing anything, exactly which capabilities are theirs to change and which are not, and a plain member reads the role they hold from their own account page without holding a single administrative permission.
