# Roadmap: One press, three answers

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary); Member as the assignee who owes the answer (secondary)
- **Theme:** Meetings & cadence (follow-up and rhythm)
- **Date:** 2026-09-20
- **Revisits:** [[docs/roadmap/0087-the-promise-the-room-hears-back]]

> **Shipped.** An action item row settles through one cycling control instead of three separate
> affordances, a due date reads as a target rather than a verdict, and the session a promise is
> answered at is a link to that session.
> Every form that names a person now uses one shared field, which lists the roster alphabetically
> with each member's face beside their name.

## Shipped

Collapsed the row's three settle affordances into **one cycling control**: a first press closes the item, a second marks it won't do, a third reopens it.
Settling a `DONE` item that way publishes the same reopen the explicit path does before settling it, so the credit closing it gave is withdrawn rather than left standing beside a dropped promise.
Nothing confirms: a settle that is one press and reversible by the next needs no dialog to be safe, and the confirm that used to guard drop was guarding a decision the next press already undoes.
Reopening now **keeps the checkpoint** the item was settled at instead of clearing it, and a settled item **no longer late-binds** to whichever session comes next.
Settling an item that was still floating therefore **takes the pin first**, to the session it is being answered at: without that step the two rules together made a dropped point vanish from the very list it was dropped on, which is the opposite of the point.
Together those two make an item settled on a session stay listed under that session, struck through, as that session's record: the press that settled it is undoable where it happened, rather than sending the item off to be hunted for by the date it was first raised.
The edit dialog gained the **status** as a field, so a correction and the outcome that justifies it save in one pass; the correction lands first, because the server refuses an edit to an already-settled item.

## Follow-up: the status field, and the word for the third outcome

The status field first shipped as the app's generic segmented track, which gave all three outcomes the same neutral grey and stretched the full width of the dialog while its options hugged the left.
It is now **three chips carrying the row's own marks** - an empty box, a green tick, a crossed box - and the chosen chip takes its outcome's colour: done warms to success, won't-do stays deliberately colourless and struck through.
A mark is quiet on a chip nobody has chosen, so a full-colour tick never sits beside an unpicked label.
The field is a radio group rather than a tab strip, because it changes the record rather than switching between views; it hugs its content, and its three marks come from one shared component, so the list and the dialog cannot draw the same state two ways.

`DROPPED` is now read as **"Won't do"** on every surface that names it: the row's control, its tooltip, the edit dialog, the session's follow-up choice, and the settled list.
"Dropped" sounded like something that fell off the list on its own, where the record is a decision the community took - which is what the code's own comment had said all along.
The enum, the routes and the wire shape are untouched: this is what a person reads, not what the system stores.

Removed the assignee's name from the row, leaving the face alone.
A due date now always reads **"Due 11 Sep"**, tinted once that date has passed but never called overdue: the date is the target the work aimed at, and it is the checkpoint, not the calendar, that says whether the community is still owed an answer.
The tint stays borderless so the bordered "Checkpoint not reported" warning still reads louder - an unreported checkpoint is the bigger problem.
The session a row is answered at became a **link** to that session.

Replaced both of the product's ad-hoc member pickers with **one shared field**.
It lists the community's roster in display-name order with each member's avatar beside their name, and pages as it is scrolled rather than truncating at the first page.
The ordering is the server's: the members endpoint gained a `display_name` sort key, which orders the roster whole and then slices it, because names live in the identity directory rather than in the membership table.

## Deferred (open for a product decision)

- **The cycle has no way back to `DONE` from `DROPPED` directly.** Walking past a won't-do costs a third press to reopen and a fourth to close, which is right for a rare correction and wrong if it turns out to be the common miss.
- **Nothing surfaces a withdrawn credit.** Settling a `DONE` item as won't do silently removes the assignee's credit; neither the assignee nor the organizer is told it happened.
- **A roster row carries no name of its own.** The membership record names only a user id, so until the identity directory answers, an option's label is that raw id; a slow directory shows ids where names belong.
- **The shared field cannot exclude an id.** A caller that already holds a member has to decide for itself that picking them again is a no-op, which is why the presenter list still owns that rule rather than the field.

## Problem / Opportunity

0087 shipped the follow-up ritual and then buried it under its own controls.
A row carried a checkbox, a drop icon and a delete, each with its own popover or modal, so one question - what happened to this promise - read as three separate decisions, and the two that settle it looked no more related than the one that erases it.
The wording worked against the model too: an item past its due date was labelled **Overdue**, a verdict, when the due date is only the target and the checkpoint is what actually says whether an answer is owed.
Dropping an item made it vanish from the session it was dropped on, so an accidental drop could only be undone by finding the item again from when it was first raised.
Separately, every form that names a person had grown its own picker, none of them ordered, none showing a face, so the same act - choosing a colleague - looked and behaved differently depending on which form asked.

## Why it matters

The follow-up pass only works if settling a promise is cheaper than skipping it.
Three affordances and two confirms made the honest answer the expensive one, which is how a ritual quietly becomes a formality.
The shared member field is the smaller half by effort and the larger by reach: it is the component every future form that names a person inherits, so the cost of getting it right once is paid back by every form that never has to decide again.

## Open questions

- **Is a tooltip enough to teach the cycle?** The control names its next move on hover, which answers the question for a pointer and not for touch, where there is no hover to read it with.
