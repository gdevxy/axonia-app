# ADR-0055: A Self-hosted installation keeps its integrations in the application, and the deployment can override them

- **Status:** Accepted
- **Date:** 2026-10-04
- **Scope:** Repository-wide (`backend/core`, `backend/selfhosted-app`, `backend/cloud`, `frontend/`, `deploy/`)
- **References:** [[docs/adr/0002-hexagonal-architecture-with-ddd]] · [[docs/adr/0050-axonia-is-open-core-and-the-cloud-edition-is-built-on-it]] · [[docs/adr/0053-media-is-served-by-the-backend-from-private-storage]] · [[backend/docs/adr/0008-caches-come-from-a-library-chosen-by-what-they-hold]]

## Decision

**A Self-hosted installation's settings fall into three tiers, and only the middle one is edited in the application.**

| Tier | Examples | Where it is set | Without it |
| --- | --- | --- | --- |
| Bootstrap | database, identity provider, public URL, edge secret, owner group, organization id, settings key | environment only | the start refuses, naming each missing variable |
| Integration | the mail server (first), Entra Graph (expected next) | in the application, each field overridable by an environment variable | the feature is off and says so; the start is never blocked |
| Deployment | media storage | environment only | the local volume default |

For an integration:

- **The core module that needs it declares a port, and each edition supplies an adapter.**
  The mail server is `communication.MailServer`, answering `Configured` or `NotConfigured`.
  The Cloud's adapter reads its properties and is always configured, so the Cloud does not change.
  The Self-hosted adapter lives in a new `installation` module of `selfhosted-app`.
- **Secrets are encrypted with AES-256-GCM under a key the deployment supplies**, `AXONIA_SETTINGS_KEY`, never generated or stored by the application.
  Each envelope names its key, previous keys are listed in `AXONIA_SETTINGS_PREVIOUS_KEYS` and re-encrypted on start, and a secret whose key is gone reads as "can't be read" rather than failing the start.
  No API response, log line, history row, shared cache or Spring `Environment` ever holds a decrypted secret.
- **Each field has an overlay variable that, when set, overrides the stored value and locks the field** in the interface, which names the variable.
  An installation that sets every field this way is configured without anyone opening the application.
- **A save is accepted only with a test token** the server issued after a successful test of exactly those effective values, for that person, within ten minutes.
  The rule is the server's, not the interface's, and any instance can check a token another issued.
- **Every save and clear writes a change history row** (actor, time, integration, the fields changed), where a secret is only ever recorded as replaced or cleared.
- **Instances agree through Postgres alone:** each caches the resolved settings with the row's revision and checks the revision at most every five seconds.
- **Mail that cannot be sent because the server is not configured is suppressed at drain** (`SuppressionReason.MAIL_NOT_CONFIGURED`), never held for later.

## Context

Phase 5 of the Self-hosted edition left mail configured the way the Cloud configures it: Boot's `spring.mail.*` and a sender address, read once at start.
The consequence: an installation that sets no mail variable inherits the developer endpoint `localhost:1025` from `axonia-core.properties`, starts healthy, and never delivers a single mail.
Making the variables required would fix that, but would also make mail a reason a first install fails, and mail is the setting installers most often get wrong.
Each correction would then be a redeploy, usually requested by an Owner from someone in IT.

The opposite pull is just as real.
An enterprise installation is often declarative: values in a Helm chart or a GitOps repository, secrets injected from a vault, nothing typed into a web page.
A design that only works by clicking would be refused by exactly the companies the Self-hosted edition exists for.

So an integration has to work both ways, and has to say plainly when it is off, instead of failing silently.

The settings key has to come from outside the database.
Encryption at rest exists for someone who reads the database without running the application: a leaked backup, a dump restored on a laptop, a reporting account with SELECT.
A key stored beside the ciphertext hands that reader both, which is obfuscation rather than encryption, and it would mislead the security review a company runs before installing.
A key file on a volume breaks once there is a second instance, and deriving the key from another secret would tie two unrelated rotations together.

Propagation follows from ADR-0008, which keeps credentials out of Redis, and from Redis being optional in the Self-hosted edition.
A five-second revision check is one indexed read per instance, needs nothing the installation does not already run, and is fast enough for a setting changed a few times a year.

Suppression at drain follows from where `DeliveryGate` already decides: it runs at drain, so a member who unsubscribes during the grace period is respected, and "no mail server" is the widest refusal it can give.
Holding the mail instead would release a burst of stale and expired mail the day someone configures the server, and would grow without bound on an installation that never does.

## Consequences

- A fresh installation starts with no mail variable at all; the Notifications page says "Mail not configured", and an Owner fixes it in the application with a test before saving.
- The Self-hosted application excludes Boot's mail auto-configuration and its health contributor, and a guard test fails if any shipped properties file sets `spring.mail.*` or `axonia.mail.*`, which closes I3 by construction.
- The Cloud's mail behaviour is unchanged; its properties move out of `axonia-core.properties` into the Cloud's own files.
- A Helm installation never sees the settings key: the chart generates it on first install and keeps it across upgrades.
  A compose installation generates it with the same one-line command as its other secrets.
- The next integration (Entra Graph) is one more port, adapter, table and card on the same cipher, overlay, history and revision check.
- A general audit log, when it comes, can take in the change history's rows, which already carry actor, target, time and details.

## Trade-offs

- **One more bootstrap variable.**
  Accepted because the alternative protects nothing, and because a lost key costs re-entering one password, never a failed start.
- **The test can reach any host and port.**
  A holder of `mail_server:write` can make the backend open a TCP connection anywhere its network allows.
  Ports are not allow-listed, because relays legitimately listen on 25, 465, 587, 2525, 2587 and in-house ports.
  The permission belongs to the company's own Owners, an answer is a category plus one reply line, and the test is rate-limited to ten per person per ten minutes.
- **An overlay change after a test is not re-tested.**
  The interface shows "Changed by the deployment since the last test" and delivery continues, because a redeploy must never switch mail off without anyone choosing that.
  Delivery's own failure state shows a refusal within one batch.
- **Up to five seconds of disagreement between instances** after a save, during which a batch may use the previous, also tested, values.
- **Mail suppressed while the server is not configured is gone.**
  That is the intent, and the interface states that mail is off rather than letting anyone assume it is queued.
