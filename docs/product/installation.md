# Product: Installation (a Self-hosted installation's own settings and version)

- **Status:** Built for the Self-hosted edition, not yet released - an Owner sets up, tests, saves and clears the installation's mail server on the organization Notifications page, the deployment may set any of its fields instead, and every change is kept in a history; every member can read which release the installation runs and whether a newer one exists.
- **Context:** `dev.axonia.installation` (backend, Self-hosted only, in `selfhosted-app`) · `src/selfhosted/features/mail-server` and `src/selfhosted/features/installation-version` (frontend)
- **Decisions:** [[docs/adr/0055-a-self-hosted-installation-keeps-integrations-in-the-application]] · [[docs/adr/0065-a-self-hosted-installation-asks-github-for-its-newer-releases]]
- **Updated:** 2026-12-21

## Purpose

A company running axonia on its own infrastructure used to tell it about its mail server only through environment variables read once at start.
Mail is the setting an installer most often gets wrong, and getting it wrong was silent: the application started clean and never delivered, and fixing it meant a redeploy, usually by someone other than the person who noticed.
Installation is the context that moves the installation's integrations into the application itself: off until configured, never blocking a start, tested before they are kept, and still settable by a deployment that prefers to declare everything.
The mail server is the first such integration and, today, the only one.
Installation is also where an installation knows itself: which release it runs, and whether a newer one has been published, so a member filing a bug can say what they run and an operator can see that an upgrade is due.
The Cloud edition has no such context: its mail server is the Cloud's own, set by its operators, and it runs one release everywhere.

## Ubiquitous language

- **Installation** - one running Self-hosted deployment of axonia, with its one Organization and its one database.
  The word never reaches the interface: an installation has one Organization, so its settings appear on that Organization's pages.
- **Mail server** - the SMTP relay the installation sends through and the sender identity its mail goes out as: host, port, security, an optional username and password, the from address and the from name.
- **Configured** - every required field of the mail server has a value and its password, if any, can be read.
- **Test mail** - one message sent with exactly the values in the form, to a recipient of the tester's choosing, before those values may be saved.
- **Overlay** - the deployment's environment variables, one per field, that win over what is stored for that field.
- **Locked field** - a field the overlay sets: shown with the variable that sets it, never editable in the card.
- **Settings key** - the key the deployment supplies, never stored in the database it protects, that seals every secret the installation stores.
- **History** - the record of who changed the mail server, when, and which fields, newest first.
- **Running version** - the release the installation runs, with its commit, its release date and when the server started; known to every part of it (server, edge and the page in the browser) because each is built with it.
- **Unreleased** - any build the release workflow did not make: it carries no version and asks for no update.
- **Update check** - the server's own question to the public release list of axonia: is a release newer than the running one published?
- **Up to date / Update available / Update check unavailable** - the three answers to that question; "unavailable" carries its reason (unreachable, refused, turned off, unreleased).
- **Releases ahead** - how many published releases are newer than the running one.

## Capabilities

- **An Owner sets up the mail server in the application.** The "Mail server" card leads the organization Notifications page, above the kill switch and the roundup.
  With nothing set it reads "Not configured" with a "Set up" button; once configured it shows one line of facts, such as `smtp.acme.com:587, STARTTLS` and the sender, with "Edit".
- **A save is accepted only once a test mail with exactly those values has gone through.** The test runs on the backend with delivery's own timeouts, so it reaches exactly what delivery reaches, and answers either "Test mail accepted by ..." or a plain category such as "Authentication failed" with the server's own reply line beneath it.
  Any edit after a passing test disables Save again; the server enforces the same rule, so no route around the card can store untested values.
- **A stored password follows only the server it was entered for.** An absent password keeps the stored one only for the same host, port and username and no weaker security; otherwise the test or save asks for the password again.
  A password the deployment sets is only ever sent to the server it was set for.
- **A cleared mail server stops mail at once.** Clear needs no test, is confirmed in a dialog, and leaves any field the deployment sets as the deployment sets it.
- **The deployment can set any field instead.** Each of `AXONIA_MAIL_HOST`, `AXONIA_MAIL_PORT`, `AXONIA_MAIL_SECURITY`, `AXONIA_MAIL_USERNAME`, `AXONIA_MAIL_PASSWORD`, `AXONIA_MAIL_FROM_ADDRESS` and `AXONIA_MAIL_FROM_NAME`, when set, overrides its field and locks it, shown as "Set by" the variable.
  `AXONIA_MAIL_PASSWORD` applies only when `AXONIA_MAIL_HOST`, `AXONIA_MAIL_PORT`, `AXONIA_MAIL_USERNAME` and `AXONIA_MAIL_SECURITY` are also set by the deployment, or are already stored with the same values, so a password the deployment sets is only ever sent to its own server.
  An installation that sets all seven is configured without anyone opening the card.
- **The card says what needs attention.** "Delivery failing" with the last refusal and when it happened; "Changed by the deployment since the last test." when the deployment has moved values that were tested; "Password can’t be read" when the settings key that sealed the password is gone.
  A refusal counts only for the values delivery used: one from a batch that connected before a save never marks the saved values as failing.
  A sender the server refuses for every message of a batch counts too, though each of those messages is retried on its own.
- **The history is one click away.** At rest the card shows who changed it last and when; opened, it lists every save and clear with the fields each one set, changed or cleared, and never a secret.
- **Every member can learn whether mail can leave at all.** A member who may manage communication but not read the mail server sees "Mail not configured." in the card's place while no mail server is configured, and nothing once one is.
- **The roles matrix shows a "Mail server" group** with its two permissions, after Communication.
- **Every member sees the running version at the foot of the account menu.** The row always reads "Self-hosted" and the version; only its dot changes colour (green when up to date, pink when a newer release exists, grey when there is no answer), and a screen reader hears the state instead.
- **Every member can open "About axonia" from that row.** It shows the version, its release date, the update state, the commit and when the server started.
  When a newer release exists it names it, its release date, how many releases ahead it is, and links to "What’s new"; it never shows an upgrade command.
- **A member copies a short diagnostics block in one click,** for a bug report: every version the page can see, the commit, the start time and the update state.
- **A tab left open across an upgrade is told so.** When the page and the server run different releases, the dialog says which, and offers "Reload" when only the tab is behind; it never says that the parts match.

## Model & rules

- **Two permissions, and write does not imply read.** `mail_server:read` sees the mail server, its state and its history; `mail_server:write` tests, saves and clears it.
  A save answers a holder of `mail_server:write` alone with nothing but the new revision.
  Both are Self-hosted only, contributed by this context to the edition's catalog, and the Owner role holds both from the founding; an installation founded before they existed has them granted to its Owner role by a migration.
- **The Notifications page shows to a holder of either `communication:write` or `mail_server:read`.** A holder of `mail_server:read` alone sees the card and nothing else there.
- **Mail is never held for a mail server that is not there.** While the installation has none, every mail is dropped rather than sent, recorded as not sent because no mail server is configured, and counted as could not be reached; configuring one later never releases a backlog of stale mail.
  In-app entries and chat posts need no mail server and are unaffected.
- **A field resolves to its variable when the deployment sets one, otherwise to its stored value.** The deployment is the operator's authority: a redeploy that changes tested values never switches mail off on its own, it only makes the card say so.
- **A save is checked against the revision the form was opened on.** Two Owners editing at once cannot overwrite each other: the later save, or clear, is refused as changed by someone else since the form opened.
- **Every instance agrees within seconds.** The database is the only channel: an instance that saves uses the new values at once, every other instance within five seconds, and no secret passes through any shared cache.
- **Test mails are rate-limited** to ten per person per ten minutes, because a test opens a connection to whatever host and port the form names.
- **The settings key seals every stored secret and is never stored beside it.** A reader of the database alone, such as a leaked backup, holds the sealed password and not the key that opens it.
  Rotating the key is a deployment act: the old key moves to `AXONIA_SETTINGS_PREVIOUS_KEYS`, the next start re-seals the password under the new one, and an installation with several instances rotates in three deploys so no instance ever meets a password sealed by a key it does not hold.
- **Losing the settings key costs one password, never a start.** The installation starts, the card reads "Password can’t be read", mail stops, and an Owner entering the password again, with a passing test, restores it; a password the deployment sets is not stored, so it is not lost.
- **The history keeps who acted, and that is personal data.** Each change records its actor; erasing that person clears the actor, and the card then shows "Deleted member" as rosters do.
  A person's data export lists their own changes as `installation.json`, and the whole-Organization export carries the full history.

- **The update check never slows anything and never shows an error.** It answers within two seconds at the most, serves the last good answer when GitHub is slow or unreachable, keeps a good answer for six hours, and asks again no sooner than ten minutes after a failure.
- **The update check identifies nothing.** It is anonymous and carries no organization, host, member count or version; the browser never takes part in it.
- **The update check is on by default and a deployment can turn it off,** after which no outbound call is made and the dialog says "Update check off".
- **Versions compare by release order, never by text,** and an installation running something newer than every published release counts as up to date.

## Boundaries

- **Communication** owns delivery and asks for the mail server through a port; this context answers it in the Self-hosted edition, and the Cloud answers it from its own properties.
  Communication decides that a mail meeting no mail server is suppressed; this context only says whether there is one.
- **Access** owns permissions and roles; this context contributes its two permissions to the Self-hosted catalog and checks them on every call.
- **Privacy** owns export and erasure; this context contributes its history to both.
- **The deployment** owns the bootstrap settings, the settings key and media storage, which are never settable in the application, and whether the update check runs.
- **The release pipeline** owns the version every part carries; this context only reads it, and never trusts a runtime setting for it.
- **GitHub's public release list** is the authority on which releases exist; this context asks it and offers no upgrade of its own.
