# Product: Communication

- **Status:** Live - the spine (message catalogue, member preferences, the outbox, governance, rendering and delivery) is built and draining on a schedule; thirteen message types run over it today: three owned by [[docs/product/events]], one by [[docs/product/roundup]], one, never mailed, by [[docs/product/learning]], and eight by [[docs/product/mentoring]].
  Producing and draining run on separate schedules, and a sender can read what happened to a message it sent and ask for the message itself rendered before it goes to anyone.
  A draining pass works the queue until it is empty or its time is up, rather than sending a single batch and then waiting for the next pass, so what limits how fast a message reaches a large audience is the rate the mail provider will accept, applied for as long as a pass runs.
  The spine carries three channels: a message can leave to a person's inbox, go into as many of a community's own Slack or Teams rooms as it has named, and land in the recipient's own notification panel inside the product.
  Every hour a message states is read on **the clock the recipient reads**, named by the city it belongs to, with the session's own hour beside it whenever the two differ - so a message never leaves carrying an unlabelled time, and never leaves carrying UTC.
  A leader can also send a message already sent into one room that missed it, once per room.
  The outbox it all runs through is bounded: a message and its per-recipient rows are kept for ninety days, after which the content goes and a counts-only record of the message survives.
- **Context:** `dev.axonia.communication` (backend) · `src/features/communication` (frontend)
- **Roadmap:** [[docs/roadmap/0047-a-voice-for-the-session]] · [[docs/roadmap/0048-the-periodic-roundup]] · [[docs/roadmap/0049-meet-engineers-where-they-already-are]] · [[docs/roadmap/0050-a-wrap-up-worth-opening]] · [[docs/roadmap/0051-an-upcoming-notice-you-control]] · [[docs/roadmap/0056-somewhere-for-a-message-to-land]] · [[docs/roadmap/0084-smart-scheduling-with-timezones]] · [[docs/roadmap/0103-how-the-hour-felt]]
- **Updated:** 2026-12-10

## Purpose

axonia used to speak only when a member opened it.
A session open for sign-up next Tuesday, the talk given last week, the recording and resources a session left behind - none of it reached anyone who did not visit the app.
Communication is the context that lets axonia reach out on its own: it owns *whether a member gets a message* and *how it leaves*, so that every other context - Events and the periodic roundup today, and other channels later - can own *who cares* and *what it says* without reimplementing consent, delivery, or an unsubscribe.
It is the reason a member who missed a session can still learn it happened, the reason a leader no longer types up a wrap-up by hand, and the reason a quarterly account of an organization's own work can reach people who never open the product.
It also owns the other half of that job: keeping, inside axonia itself, the record of everything it ever sent a member, so that reaching out and being answerable for having reached out are the same context's responsibility.
Mail leaves and is gone; the record is what a member has left when it does.

## Ubiquitous language

- **Message type** - the catalogue of things axonia can send: today, a session's **reminder**, its **wrap-up**, an **awaiting-close nudge** to the people who ran it, an organization's **quarterly roundup**, and the **open to questions notice** that tells a learner someone opened up on an area they want to learn.
  A message type is what a member's preference is keyed on, what decides which settings govern a message at all, and what a sender names when it asks for a message to be rendered or reports on what became of one.
- **The outbox** - the queue of what is waiting to go out, held as a **message** and its **deliveries**.
  A message is one thing being reported to one organization, said once: its type, its subject, the template it renders through, and the facts it renders from.
  A delivery is one copy of that message going to one destination, carrying its own status, its own attempts, and its own reason if governance stopped it.
  One delivery per recipient means the same wrap-up can never reach the same person twice, no matter how many times the work that produces it runs.
  That guarantee is drawn per organization: a person who belongs to two organizations that both report the same thing receives both messages, rather than only whichever was queued first.
- **A channel** - what kind of place a delivery is addressed to.
  A delivery goes to a **person's inbox** as mail, to a **room** as a post in one of a community's chat destinations, or to a **person inside the product** as an entry in their own notification panel.
  All three are the same kind of thing on the same queue, so a post and an entry inherit every property mail already has: retry, backoff, bounded attempts, recovery from an interrupted send, one transaction per delivery, and the one frozen account of what the message says.
  Only two of them leave the product; the third never does.
- **An entry** - one message as it appears in the panel of the person it was sent to.
  It is a delivery like any other, pointing at the same frozen account of the message its email renders from, so what a member reads in the product and what they read in their inbox cannot drift apart.
  "Sending" one is only the mark that makes it visible, since there is no transport it could fail on.
  An entry is unconditional: no member preference and no organization setting can stop one being recorded.
- **The notification panel** - a member's own record of every message the spine delivered to them in the organization they are currently in, newest first, with the unread ones marked.
  It carries no filter of any kind: every entry already names the community it came from, and a member of two or three communities has a short list rather than a haystack.
  What an entry says is rendered from the message's frozen facts at the moment it is read, never stored a second time.
- **A chat destination** - one room a community's posts go to, owned by the community and known here only as an identity to post to and ask about.
  A community has as many as it needs rather than one, so a message can reach several rooms and several chat products at once.
  A destination is an address, not an audience: nobody subscribed to it, and everyone who can see that room sees what axonia posts there whether or not they are a member of the community.
- **One delivery, one post, one destination.** A chat delivery is a post to exactly one destination, carrying that destination's own attempts, its own backoff, its own terminal-failure verdict and its own health.
  One revoked webhook therefore exhausts only its own retries; the room beside it still gets its post.
- **Expansion** - how a message that has not yet been sent learns where it is going.
  A message is queued with a single **placeholder** chat delivery that names no destination at all.
  When that placeholder is first picked up, it resolves the community's destinations *at that moment* and expands into one real delivery per destination, then retires without ever being sent, recorded as having fanned out.
  Resolving at the moment of sending rather than at the moment of queuing is the whole point: up to two days of lead time or grace can pass in between, and a leader who adds a room inside that window must have the message they are waiting for arrive in it.
  Expansion is safe to repeat, so a worker that dies midway through leaves no duplicate posts behind.
- **Destination health** - what became of the last attempt to post to one destination, kept per destination so a webhook that stopped working is discovered rather than failing quietly forever, and so one broken room never advances another room's failure count.
  A revoked webhook is unambiguous and breaks that destination on the first refusal; ordinary weather - a rate limit, an outage, a timeout - has to happen three times in a row.
  Any success clears it, and so does a leader saving a new address.
- **A catch-up** - a post into one named room of a message that has already gone out, sent at a leader's request because that room did not get it: it was added after the send, it was broken at the time, or posting to it was given up.
  It is the same delivery the room would have had, on the same queue, so it is retried, governed and recorded like any other, and it renders from the message's frozen facts, so it says exactly what the email said.
  It never mails anyone again.
  Who asked is kept on the delivery as `requested_by`, so a post that arrives late reads as made at a leader's request rather than as a row that appeared from nowhere.
- **A test post** - one trivial message sent to a single destination immediately, outside the queue, so a leader can confirm that room works without waiting for a session, and confirm a fix rather than guessing.
  It records that destination's health exactly as a real post does.
- **An in-app only message** - a message type that only ever becomes an entry: it is never mailed and never posted to a room, so it has no mail preference and no toggle in a member's settings.
  The open to questions notice is one.
- **A message about a person** - a message whose whole content is a fact about one named member, such as the notice that a member is now open to questions.
  It exists only to say something about that person, so it is theirs as much as its recipients'.
- **A sender** - the context that knows a message is due and who it concerns: Events for the three session message types, the periodic roundup for the fourth, [[docs/product/learning]] for the open to questions notice, and [[docs/product/mentoring]] for its own eight.
  A sender hands Communication a message type, a list of recipients, and the facts to render - never an address, and never a template's job.
  Every message type belongs to exactly one sender, and every sender answers for its own types when governance asks whether a message may still go out.
- **The sweep** - two recurring passes, on separate schedules, each walking one organization at a time.
  **Producing** discovers newly due work and enqueues it; **draining** sends whatever is ready.
  Producing tracks a watermark per producer - the instant it last produced through - and claims only what fell due since, so a tick with nothing new due does almost no work instead of re-deriving a rolling window from scratch.
  Draining keeps going until nothing is left ready or the pass has spent the time it is allowed, and commits one delivery at a time, so a failure, or a hard kill, touches at most the deliveries in flight and never the rest of the pass.
- **Governance** - the four checks a queued delivery passes through before it leaves: does the organization allow this kind of mail at all, does whatever the message is *about* still have this type switched on, does the member want it, and does the recipient still belong to whatever the message concerns.
  A mail meets one check before them: is there a mail server to send it through at all.
  The middle two questions are the same question asked of different things depending on the message type - a community for a session's message, the organization itself for its roundup - and the fourth follows suit: still a member of the community, or still present in the organization's directory.
  Every check runs at the moment a delivery is about to leave, not when it was queued, so a preference changed in between is always honoured.
- **A recipient who is in the organization** - what every delivery to a person asks last, mail and entry alike.
  Somebody whose membership has ended or whose profile is inactive receives neither, and messages queued once they are back reach them again.
- **Suppression** - a queued delivery that governance stopped, kept on record with the reason rather than deleted, so "why didn't I get this" always has an answer.
  It is decided one recipient at a time, so one person's opt-out holds back their copy alone and everybody else on the same message still hears about it.
- **A member's notification preference** - a per-message-type choice about **mail**: whether that kind of message arrives in their inbox, or only in their panel.
  Every message type starts on; a member who never visits their settings has made no choices and receives everything by default.
  It governs no other channel, which is what makes switching one off safe rather than a choice between noise and ignorance.
- **Retention** - the ninety-day life of the outbox.
  A message and every one of its per-recipient rows are removed together once none of them is still waiting on anything, so a message never reports on only the recipients that happened to outlive it.
  What a message *said* is gone at that point; nothing can re-render or preview it, and who received it is no longer answerable per person.
- **The expired-message record** - what survives that removal: the subject the message was about and the five counts of how it went, and nothing that identifies a recipient.
  A subject can name the person a message was about; such a record is deleted when that person is erased.
  It exists because the outbox recognises a message by its subject: delete the last trace of one and the product would forget it was ever sent, and a re-release of a three-month-old wrap-up would reach a whole community a second time.
  A subject with such a record can never be sent again, by anyone, for any reason.
- **A community's communication settings** - how far ahead the reminder goes out, how long after a session closes the wrap-up waits before sending, and a separate on/off switch for each of the two member-facing message types, all set at the community level.
- **Delegated communication management** - the right to govern how a community reaches its people, grantable by an organizer to ordinary members the same way every other community management axis is, rather than living only with organizers.
  It covers the community-wide settings and an individual session's own reminder and wrap-up alike - previewing one, moving it, or suppressing it - because they are the same power at two scales: whoever is trusted to decide whether wrap-ups go out at all is trusted to reschedule one.
- **The organization kill switch** - one setting that stops every **outbound** message across an entire organization: a community's session reminders, wrap-ups and close-out nudges, and the organization's own quarterly roundup alike, by mail and into chat rooms - the lever an enterprise organization needs when its members arrived through provisioning and never chose anything.
  It does not reach the notification panel, and the copy an administrator reads says so.
  A panel inside a product somebody is already signed into is not axonia contacting them, and an organization that has silenced its outbound mail is exactly the one where the in-app record is the only record there is.
  An administrator finds it, and the roundup's own switch, in the organization's Notifications settings section.
- **The shell** - the shape every message shares, so that a member reading two different kinds of message reads them the same way.
  It opens with whoever is sending, states what the message's date *means* rather than only when it is, and closes with the axonia wordmark and one line saying why this person is receiving it.
- **The reader's clock** - the zone one recipient reads hours on, asked of [[docs/product/identity]] through the same directory a send resolves an address from, so a preview and the message that follows it cannot disagree about what time it says.
  Every message that names an hour names it on that clock and says which city it is - "18:00 in Paris", never a bare "18:00" that means something different to everybody who opens it.
  Where the session's own zone is not the reader's at that instant, the session's hour is stated beside it in brackets, so a member reads both the time they are being asked to attend and the time the community calls it.
  A recipient the product has no clock for reads the session's own hour, which is a fact about the session rather than a guess about them.
  A date with no hour is a date: it is stated on the session's own clock and carries no zone at all, because a day does not have one.
- **The sender's identity** - who a message comes from, carried as content rather than as decoration: a name, its initials, and a tint.
  It is a community for a message about that community's session, and the organization itself for a message about every community at once; the shell renders either without needing to know which it was handed.
  A member of six communities can tell six messages apart at a glance, which is the difference between a message and a notification.
- **Unsubscribe** - a member's way out, useable two ways: a one-click control most mail clients render directly in the message, and a link in the message itself that needs no sign-in.
  Either one flips exactly the one preference the message concerned - never anything else, never for anyone else.

## Capabilities

- **A member reads everything that was ever sent to them, inside the product.** A bell in the header carries a count of what is unread; the panel behind it lists every message the spine delivered to them, newest first, each naming the community it came from.
  Opening one goes to whatever it is about and marks it read; one action marks the lot read.
  It is the answer to "what did I miss", for a member who reads the product rather than their inbox, who deleted the mail, or whose own preference held it back.
- **A member turns mail off without losing the message.** Every message type that can be mailed shows as a toggle in one place in account settings; turning one off stops that kind of mail arriving in their inbox and changes nothing about the record in their panel.
  That is the whole point of the control: silencing a kind of mail is a decision about interruption, not a decision to stop being told.
- **A member unsubscribes from inside the message itself.** No sign-in, no navigating into the app - one action, from the message, stops exactly the kind of mail that action came from.
- **A community controls its own communication.** An organizer, or a member the organizer has delegated the right to, sets how far ahead the reminder goes out, how long the wrap-up waits after a session closes, and switches either message type off for the whole community.
- **A community speaks into every chat room its people already read.** The same leader names as many Slack or Teams destinations as the community needs, and its session reminders and wrap-ups arrive in all of them as well as in members' inboxes, rendered natively for each product rather than as a forwarded email.
  A stored address is never shown back - a leader sees the name they gave it, which platform it belongs to, and enough of the address to recognise which one they pasted.
  Naming a destination means saying which chat tool it is, because the two products' addresses look nothing alike and neither one announces itself: a leader is asked rather than guessed at, and the address is then held to the tool they named.
  axonia posts only to an address belonging to a chat product it recognises, checked when the address is saved and again before every send.
- **A wrap-up reads as a poster of the session, in the order a reader who missed it needs.**
  The recording leads as a band with a play disc, the duration and a footer of talk count, attendance and an "Open session" link; a session without a recording leads with its date and links to the session page instead.
  The vote card follows when feedback is open, then the **Takeaways**, then the **Talks**, then **Action points**, **Checked**, **From the session** and a **Next up** chip.
  Each talk is a row with the presenter's initials, title, byline, a short description, its tags and quiet links labelled by the resource's title or the site's host, never a raw address.
  The band's backdrop is the community's own composed hero thumbnail, shared with the roundup, and falls back to the community's accent and then to neutral tints when there is no hero.
  A wrap-up frozen before this layout existed still renders in it, with each missing part left out.
- **A wrap-up asks how the session was while that can still be answered.** A wrap-up produced while the session's feedback window is open carries one more block: "How was it?", "Two taps, anonymous, open until" the day the window closes on the reader's clock, and a "Give feedback" link to the session page with the feedback card in view; its chat post states the same ask with the same day.
  The ask is a vote card directly under the recording, and its "Give feedback" button is the wrap-up's one pink button.
  No answer is given inside the message: link scanners follow links, and an answer one click away in a mail would be cast by a scanner rather than a person.
  The content is the same for every recipient, as every message's is: a presenter or a reader who is not a member follows the link to a page that simply does not invite them.
  Like every fact a message carries, the ask is settled when the wrap-up is produced, so a wrap-up produced after the window has closed carries none.
- **A room added late still receives the message already waiting.** A destination named after a reminder was queued but before it goes out still gets that reminder, because where a post is going is decided when it is sent, not when it was queued.
- **A leader confirms one destination works, and learns which one stopped.** A test post proves a single room immediately; a destination that has stopped working says so on the community's own overview, by name, not only for a leader who thinks to go looking.
- **A leader sends a message to a room that missed it.** For a sent session wrap-up, or a sent reminder whose session is still scheduled and has not started, a leader who governs the community's communication can post it into one of the community's current rooms that did not get it.
  A room did not get it for one of three reasons, all answered by the same action: it was added after the send, it was broken when the message went out, or posting to it failed for good.
  Each room is shown with what became of it: sent, sending, ready to send, failed with the offer to send again, or not sent.
- **Every destination's outcome is answerable, including the ones that were not posted to.** A destination the product knew about but did not post to still leaves a record saying why, so "why did nothing arrive in that room" is answered from what happened rather than inferred from an absence.
- **An organization can stop everything it sends outward at once.** One organization-level setting overrides every community and every member preference beneath it, for mail and for chat rooms alike, and leaves what members see inside the product untouched.
- **The outbox stays bounded without anybody tending it.** A daily pass removes messages older than ninety days along with all their per-recipient rows, so what the product holds about who was told what does not grow forever.
  A sender reading back on a message that old still gets its counts, because the counts outlive the content.
- **A sender reports what is due without knowing how it is delivered.** A context that has something to say hands over a message type, its recipients, and the facts describing it; Communication resolves who is still eligible, renders the message, and delivers it.
- **A sender reads what happened to a message it sent.** For one message type and one subject, Communication answers how many recipients are still pending, how many were delivered, how many were suppressed by governance, and how many could not be reached at all - counted separately, so a sender can tell a real delivery failure from a member's own opt-out rather than one blended "could not be reached" number.
- **A sender previews the exact message before it goes out.** Rendering is available on demand, not only at send time, through the same renderer and the same facts the drain itself uses - a preview that could diverge from the real message would be a bug, not an accepted approximation.
  Previewing takes the message type as an argument rather than existing once per kind of message, so that guarantee holds for every message type by construction instead of being re-established, and drifting, for each new one.
- **Delivery is resilient to failure and to redeploys.** A delivery that fails to send is retried with backoff; a delivery stuck mid-send because the process handling it was interrupted is picked back up rather than lost; a delivery that keeps failing past a bounded number of attempts stops retrying and is left visible rather than retried forever.
  Each of those is decided on one person's copy, never on the message as a whole, so exhausting the attempts for one recipient leaves everybody else's still to come.
  A refusal that is about the account rather than about one message - an exhausted quota, a rejected credential, the provider asking for less mail - pauses the queue instead of spending everyone's retries: whatever that pass had taken up goes back to waiting with its attempts untouched, and the next pass picks it up as though it were the first.
  Nothing is given up on for a reason that had nothing to do with it.
  A refused sender or a refused connection holds that organization's mail only; its in-app and chat messages keep being delivered.
- **Delivery goes no faster than the mail provider allows.** Sending is paced to the rate the provider publishes, on one budget shared by however many copies of axonia are running rather than one budget each, because the limit belongs to the single account every organization's mail leaves through.
  A message that arrives at that ceiling waits for the next opening, a fraction of a second later, rather than being put off until the next pass: the pace decides how quickly a queue drains, never whether it drains at all.
  Only a message actually handed to the provider spends from that budget, so a queue of messages governance suppresses does not consume the room real mail needs.
  A busy hour therefore takes longer to clear rather than running into the provider's own refusals.

## Model & rules

- **The spine knows nothing about the messages it carries.** Communication has no notion of a session, a community's schedule, or what "wrap-up" means as content - it receives a message type, a rendering template, resolved recipients, and a bag of already-assembled facts, and its own job stops there.
  Everything domain-specific about *why* a message exists and *what it says* belongs to the sender.
- **One delivery per recipient is the whole idempotency guarantee.** A sender's work can run repeatedly - on a redeploy, on a retry, on an overlapping tick - and never send the same thing twice to the same person, because a message is unique within its organization by type and subject, and a delivery is unique within its message by recipient.
  Scoping that uniqueness to the organization is what stops two organizations reporting the same thing from cancelling each other out: unscoped, whichever queued second would silently find its work already done.
  Every other boundary this context draws sits at the organization, and this one sits there with them.
- **A message comes from a community or an organization, never from axonia.** Nobody subscribed to axonia's mail; they joined a community, or they work somewhere, so the sender leads and the wordmark sits at the foot as the host rather than the sender.
  Every message says in one line why the person receiving it is receiving it, and that reason names the sender too.
- **Every declared message type is claimed by exactly one sender, and an unclaimed one stops the product from starting.** A type nobody answers for is a mistake in the product, not a message to be quietly withheld: left to run, its deliveries would be judged by whichever sender happened to be asked, fail closed, and be suppressed forever under a reason that names a setting nobody ever touched.
  That failure has no symptom anyone would notice - no error, no alert, just a person who never receives something - so it is caught when the product starts rather than when a message is sent.
- **Every link in a message names its organization.** Session mails, calendar pages, open-door notices, mentoring mails and the roundup all carry the organization they concern, because a community address is unique only within its organization.
  When a member opens such a link while signed in to another organization, the Cloud app enters the named one before showing the page, once per tab, and removes the marker on arrival.
  The footer shared by every message reads "Sent to members of <organization>.", so a reader sees which organization a message speaks for.
- **A message carries exactly one call to action.** A second thing worth doing is offered as a link, never as a competing button, because two equal asks are how neither gets answered.
  A wrap-up's chat post is the one exception: its recording is a second, plain button beside the primary "View the wrap-up", because a meeting recording's address runs to a thousand characters and a chat card has no other place to hide it.
  The mail keeps its single button.
- **The facts a message renders are frozen when it is queued, and read whenever it is finally sent.** Real time passes in between - a grace period, a lead time, a retry, an organizer previewing the row days later - so nothing a message says may be relative to the moment it is read.
  Anything about elapsed time is settled at the moment the message is produced and stated as a fixed claim; a stored "two days ago" would still say "two days ago" a week later.
  This is the exact opposite of how governance is resolved, and deliberately so: what a message *says* is fixed when it is queued, while whether it may go out at all is decided when it leaves.
- **A message's facts are written once and read by every one of its recipients.** Two people told about the same thing are told the same thing, not by convention but because there is a single account of it and no second copy that could ever say something else.
  Repeating the sender's work cannot produce a divergent version of a message already queued, since there is nowhere for a second version to live.
- **A community's own colour reaches the message as content, already resolved.** Mail cannot evaluate the product's colour tokens, so a tenant's chosen accent arrives as a settled value rather than a reference the message would have to look up.
  Because a community may choose any colour and none is checked for legibility, the resolution guarantees a readable contrast rather than reproducing the app exactly - a message gets one chance to be read, with no theme and no hover to fall back on.
  A community that has chosen no colour still gets a stable one of its own rather than a neutral default, and it is the same colour that community wears inside the product.
- **A member's default is to receive every message type by mail.** Absence of a stated preference means "on"; opting out is the only choice a member's row records.
- **An entry in the panel is unconditional, and that is what makes the mail toggle safe.** A four-way per-channel choice would have two states nobody benefits from: "in-app only" for somebody who does not sign in is a message delivered to nobody, and "none at all" recreates the original problem, where opting out and never having been told are indistinguishable.
  Making the in-app record unconditional deletes both states rather than managing them.
  The accepted cost is real: a member cannot silence the unread count for a kind of message they do not care about.
- **Governance is checked when a message is about to leave, never earlier.** Grace periods and lead times mean real time passes between a message becoming due and it actually sending; whatever a member's, a community's, or an organization's setting says at the moment of send is what governs, not what it said when the message was queued.
- **Five layers for a mail, each narrower than the last, each able to stop a delivery on its own.** Whether there is a mail server at all is checked first, for a mail only: a mail that meets no configured mail server is stopped before any setting is asked, because with no server nothing any setting says can send.
  Only a Self-hosted installation whose Owner has not yet set up its mail server meets that check; an entry or a post needs no mail server and never meets it.
  The four layers after it apply to every delivery: the organization kill switch is checked first and stops everything beneath it; the subject's own per-type setting is checked next - a community's for a session message, the organization's own for its roundup; a member's own preference after that; and finally, whether the recipient still belongs to what the message concerns - a member who left the community, or the organization, between the message being queued and their copy being sent receives nothing.
  The second layer's refusal is recorded as the subject having this kind of message switched off, without the record needing to know whether that subject was a community or an organization.
- **An entry passes two of those four layers, and not the two a room skips.** It keeps the two that answer whether this message should exist for this person at all: a community that has switched wrap-ups off is not sending wrap-ups, so there is nothing to record, and somebody who left the community during a reminder's lead time is owed no entry about it.
  It skips the two that answer whether axonia may contact this person by this route - the organization's kill switch and the member's own preference - because that is not a question a record inside the product asks.
  A stopped entry is stopped for one of the same reasons a stopped email is; the panel invents no new vocabulary for refusing.
- **A room passes two of those four layers, and the two it skips are meaningless rather than inconvenient.** An organization that has stopped all outbound mail has stopped its posts too, and a community that has switched a message type off has switched it off everywhere.
  The other two do not apply: nobody subscribed to a room, so there is no preference to honour and no membership to check.
  In their place a post answers two questions only it has - is there still a destination to post to, and is that destination still working - each recorded with its own reason when it stops one.
  Both are asked of one named destination, so a community with one broken room and one healthy one has exactly one post stopped and exactly one delivered.
  Stating that asymmetry rather than hiding it is deliberate: a member who has silenced session mail will still see the post in the channel their team reads.
- **A post reaching people the community never did is the accepted cost, and the moment of adding a room is where that decision is made.** A chat destination is not a membership: posting into it reaches people who consented to nothing through axonia, and possibly a wider audience than the community itself.
  The mitigation is honesty where the choice is actually made - one sentence, directly above the action that adds a room, saying that a post carries the same content as the email - not a thinner post, because a leader who still has to retype the details has gained nothing.
  Stated once at the point of decision it is the decision; repeated on every visit to a settings page it is furniture nobody reads.
- **A post and its email are one message said twice, not two messages kept in step by hand.** Both render from the same frozen facts, so a fact that reaches one and not the other is a defect rather than a divergence somebody notices months later.
  What a message *says* in a room is decided once; each chat product decides only how it looks.
  A post leads with the session title, lists talks and resources as bullets with each presenter set apart from the talk title, and names every link by its title rather than printing its address.
- **Member-typed text entering a chat product is escaped, and that is a rule rather than a nicety.** A session title is text somebody typed, arriving in a markup dialect; a title shaped like a link must arrive as the text it was, never as the link it was trying to become.
- **The closing note is formatted from one small subset, rendered natively everywhere it is read.**
  Bold, italics, links, bullet and numbered lists (one level of nesting) are understood; only http(s) links become links, and anything else, including headings, images, raw markup and code, stays literal text.
  The note is kept as written and rendered at the moment of reading: as styled HTML in the mail, as plain text in its twin, and as native Slack and Teams formatting in a chat post.
  A chat post is cut at a block boundary at the platform's limit and ends with "…", leaving the "View the wrap-up" action to carry the reader to the rest.
- **Where a post is going is decided when the message is sent, never when it was queued, and later only at a leader's request for one room.** Up to two days of lead time or grace can pass in between, and a leader who names a room inside that window must have their next message arrive in it.
  So a message is queued with a placeholder that names no room at all, and the placeholder resolves the community's destinations and fans out into one post each at the moment it is picked up.
  A community with nowhere to post records that placeholder as stopped, saying so, which keeps "why did nothing post" answerable from the record rather than inferred from an absence.
  A community whose last room is removed in the instant between the placeholder being admitted and it fanning out records the same thing, rather than claiming a fan-out that reached nobody.
  The one exception is the catch-up: once the send has settled, a leader may ask for one room that missed it, and that request writes only that room's own post.
  It never re-runs the sender's work and never touches anybody's mail.
- **A room is sent a message at most once, and a catch-up never overrides a decision.** A room whose post went out, or is waiting, sending, being retried or stopped by a switch, is refused, so a double click or two leaders at once post at most once.
  A room is offered only when the chat side of the message has settled as fanned out or as having had nowhere to go: that is, the message genuinely went out on the chat side, or would have with a room to go to.
  A room with no post of its own is offered, as is a room whose post was stopped because the destination was broken, or given up on after its attempts; the broken one is asked again and stopped again if it is still broken, staying offered.
  A message whose chat side was stopped by the organization kill switch or by the community's own switch for that type is never offered a room, because that was a decision and not a miss.
  Nothing is offered once the message's content has been removed by the daily retention pass, ninety days after it was written, since there is nothing left to render.
  A catch-up counts rooms and never people, so a sender's numbers stay what they were.
- **A room that is already broken still gets a post written for it, and then stopped.** Skipping it would erase the evidence: the record must be able to say that this room was known about and deliberately not posted to, rather than leaving a silence indistinguishable from a room nobody ever named.
- **Each room's failure belongs to that room alone.** A failed post advances the failure count of the destination it was addressed to and no other, so a dead webhook can never break a healthy room by proxy, nor hide behind one.
- **A room removed after the fan-out is not an error.** A leader may delete a destination while a post for it is still in flight; that post is stopped for having nowhere to go, the same answer a community that never named a room gets.
  Nothing in the delivery record forces a community's decision about its own rooms to cascade into the queue.
- **Posting to N rooms changes none of a sender's numbers, and neither does the panel.** What a sender reads back counts the people a message reached by mail; a room is not a person and a member's own entry is not a second recipient, so "delivered: 41" still means 41 people whatever else the message did.
- **A message expires all at once or not at all.** A message with even one recipient's copy still waiting, sending or retrying is left entirely alone until a later pass, because removing the finished copies first would leave the message reporting on only the survivors - and "delivered: 6" when thirty-five copies aged out first reads as a delivery failure to anyone looking at it.
  A message goes when its last copy goes; retention is a second reason for that one rule, not a competing rule.
- **The content expires, the record does not.** Keeping a counts-only record of an expired message is not sentiment about old numbers: the outbox recognises a message by its subject, so deleting the last trace of one would let a re-release of a long-past wrap-up find nothing to collide with and reach a whole community a second time.
  Keeping the record is also what lets a sender's own view still say a message was sent, long after there is nothing left to show.
  It is created only by expiry, never when a member exercises erasure - inventing counts for a message removed because its last recipient asked to be forgotten would resurrect facts about that person.
  For the same reason, a record whose subject names a person is deleted when that person is erased, by the sender that knows how its own subjects are written.
- **Erasing a person takes every message about them, for everybody.** A message that exists only to say something about one member is deleted with every recipient's entry when that member is erased, rather than surviving in other people's panels; a message merely received by them keeps its other recipients, as before.
- **An in-app only message passes the same two layers every entry does.** Its type has no switch at its subject, so the first never stops it, and a recipient who left the community it concerns before it reached them is owed no entry.
- **A post spends nothing from the mail allowance, and a refused webhook never pauses a pass.** The shared allowance exists because every organization's mail leaves through one provider account; a request to a tenant's own webhook spends none of it and must not make real mail wait.
  The mirror matters more: a refusal about the mail account is not about the message that met it and correctly pauses the pass, whereas a refusal from a webhook is about exactly one room and must never stop that organization's other mail, nor the post going to the room beside it.
- **axonia will make an outbound request only to a webhook belonging to a chat product it recognises.** The address a tenant supplies is checked when it is saved and checked again before every send, because an address stored by an older version of the product is not something a newer one may trust.
  What is recorded when a post fails names the host it was talking to and never the address itself, which is a credential for the room.
- **A suppressed delivery is kept, not discarded.** Every delivery governance stops is recorded with the specific reason it did not go out, so the answer to "why didn't this person get it" is always available rather than inferred.
- **A governance suppression is never disclosed as a delivery failure.** A recipient with no known address genuinely could not be reached; a recipient governance stopped chose that outcome through their own preference.
  The two are counted apart, because folding a member's opt-out into a sender-visible "unreachable" count would leak a private preference to whoever is reading that count.
  A mail stopped because no mail server is configured counts as could not be reached: nobody chose that outcome, and the sender is owed the number.
- **Nobody is mailed before their first sign-in.** A person the directory provisioned can be credited and assigned before they ever arrive, but their mail is held back at delivery, recorded as not signed in, until they do; in-app entries are admitted.
  It is checked at delivery like every other gate, so somebody who signs in between fan-out and delivery receives the message.
  It is not counted as could not be reached: holding the mail back is deliberate, and a sender's figures must not read it as a failure.
- **An unsubscribe link authorizes exactly one thing.** It can flip one member's preference for one message type in one organization, and nothing else - it cannot be used to read data, to act as that member anywhere else in the product, or to touch a different organization the same person belongs to.
- **Every organization's work is isolated from every other's.** The sweep processes one organization at a time under that organization's own data boundary; one organization's failure never affects another's, and no query in the sweep ever spans organizations except the one narrow step that discovers which organizations exist to begin with.
  What is isolated is data and failure, not capacity: every organization's mail leaves by the same route and draws on one shared allowance, so a large fan-out in one organization is time another organization's messages spend waiting.
  A refusal from that route stops the pass of whichever organization meets it first, though its cause was never that organization's.
- **A pass is bounded as a whole, and no organization is permanently last.** The time a pass may spend sending belongs to the pass, not to each organization in it: ten organizations with a backlog cost one pass's worth of time between them, not ten passes' worth one after another, so a pass cannot overrun the interval before the next one is due.
  That bound has a consequence worth stating plainly rather than hiding: a heavily backlogged organization can consume the whole pass before the organizations behind it are reached at all.
  What stops that becoming starvation is that the order rotates - each pass begins after wherever the previous one began, so the organization crowded out this time is the one to go first next time.
  Fairness is therefore across passes rather than within any one of them, which is the only shape available while a pass is bounded and organizations are served one at a time.
  It matters because the failure it replaces had no symptom anybody would notice: no error, no alert, an outbox that keeps draining, just never fast enough for whoever sat at the end of an order that never changed.
- **Sending a delivery and marking it sent happen in one transaction, per delivery, not per batch.** A failure or an interrupted process affects at most the deliveries it was working on; every other delivery already marked in that pass stays marked, and is never resent alongside them.
- **A delivery is recorded as sent before it is handed to the mail transport, never after.** Handing it over is the one step that cannot be taken back, so it goes last: anything that can still fail - assembling the message, recording it - fails while nobody has received anything yet, and the delivery is simply retried.
  The only remaining way anyone receives a message twice is an interruption in the instant between the transport accepting it and that record becoming durable.

## Boundaries

This context owns the **spine**: the message-type catalogue, member and community preference, the outbox and how long it lives, governance, rendering, delivery over all three channels, and a member's own record of what was sent to them.
It deliberately does **not** own:

- **What a session is, or what a wrap-up says.** [[docs/product/events]] owns the three session message types - it decides who receives each one, assembles the facts a wrap-up or a reminder renders from, and holds the decision about *when* each one is due.
  Communication carries no schedule of its own: a sender tells it a message is due now, never the other way around.
  Communication never imports anything from Events; the dependency runs one way, Events depending on Communication, never the reverse.
- **Who wants to hear that someone opened up.** [[docs/product/learning]] owns the open to questions notice on the same terms: it decides which learners care, assembles the facts naming the declarer, the area and the community, and holds the once-only promise through the outbox's own one message per subject.
- **What a quarter of an organization's work amounts to.** [[docs/product/roundup]] owns the fourth message type on the same terms: it decides the period, reads the activity, assembles the facts, addresses the letter to the organization's directory, and holds the one switch that governs whether it goes out at all.
  Communication knows only that a message is due for a subject it need not understand.
- **Generating message content.** Every message this context sends is assembled from facts a sender already holds - nothing here summarises, paraphrases, or invents prose.
  An organizer's own closing note is carried through as written, not rewritten, and only formatted by the small subset it was typed in.
- **Resolving a member's mail address.** Communication's own records never carry an address - only a member's identifier.
  The address is resolved from [[docs/product/identity]] only at the moment a message actually sends.
- **Which chat destinations a message goes to.** A destination belongs to a community, and nothing here may know what a community is.
  [[docs/product/communities-and-membership]] owns the list, the names a leader gives them, the cap on how many there may be, and each one's health; [[docs/product/events]] answers which community a given session's post belongs to, since only it can read a session's subject.
  This context asks only "where should this post go" and, per room, "may I post there and what happened when I did".
  What this context does own, and owns in exactly one place, is the judgement of which webhooks axonia will make an outbound request to at all - that is a security control, and two copies of it would drift.
- **Anything a room could be configured to want differently.** Every destination receives every post the community's own switches allow: there is no per-room filter and no per-room message type.
  That is deliberate rather than missing - a per-room type filter would make the community's own switches ambiguous, since "wrap-ups: off" would stop meaning "send none" and start meaning "send none by mail".
  A room cannot be silenced without being removed.
- **Identity and conversation in the chat product.** axonia speaks into a channel and does not listen: no slash commands, no threading, no replies, and it posts as whatever the workspace named the webhook rather than as itself.
  Buying those would mean a real installed app on each platform, and the design leaves that upgrade open rather than making it now.
- **Notifications that are not messages.** The panel shows what the spine delivered and nothing else: there is no way for another context to raise an in-app notice without enqueuing a message, and no notion here of an alert, a mention, or a badge that did not arrive as one of the message types above.
- **Live delivery of any kind.** Nothing is pushed: the unread count is refreshed when a member returns to the window or moves around the product, and the panel is correct the moment it is opened.
  A persistent connection is a real running cost for a count, and this context has decided not to pay it.
- **Who may change a community's communication settings.** That authority is granted through [[docs/product/communities-and-membership]]'s own delegation model; Communication reads the resulting setting, it does not decide who may set it.
- **The organization-wide kill switch's own authorization.** Changing it is gated by the right to manage an organization's communication, a permission in [[docs/product/access]]'s catalog; Communication only reads the resulting flag when deciding whether to send.
- **Eight mentoring message types belong to [[docs/product/mentoring]], which decides who receives each one.**
  A proposal and the reminder the day before a planned meeting are mailed, each under its own preference, and the reminder also reaches the panel.
  A decline, a reopened proposal, a meeting planned or moved, an ending and arriving words are panel entries only.
  An ask for words is never sent; its type stays declared so that entries already in a panel still render.
