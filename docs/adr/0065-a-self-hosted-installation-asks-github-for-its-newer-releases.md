# ADR-0065: A Self-hosted installation asks GitHub for its newer releases

- **Status:** Accepted (the address asked is the one [[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0]] names)
- **Date:** 2026-12-21
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

The Self-hosted backend asks GitHub's public releases API whether a release newer than the one it runs exists, and serves the answer to its own members.
The browser never calls GitHub: it reads `GET /axonia/installation/version` from its own installation, and the content security policy is unchanged.

The request is `GET https://api.github.com/repos/axonia-dev/axonia/releases?per_page=100`, with drafts and prereleases skipped.
It carries a generic `User-Agent: axonia-selfhosted`, `Accept: application/vnd.github+json`, no credentials, no trace context, and nothing that identifies the installation: no organization, host name, member count or running version.
No axonia-owned host is ever called.

The check is on by default, and `AXONIA_UPDATE_CHECK=false` turns it off, after which no outbound call is made at all.

The check is bounded and never in the way:

| Property | Value |
| --- | --- |
| Connect timeout | 1 s |
| Read timeout | 1 s |
| Longest any caller waits | 2 s, after which it is served the last answer |
| Freshness of a good answer | 6 hours |
| After a failure | the last good answer is kept, and GitHub is not asked again for 10 minutes |
| Concurrent stale reads | share one fetch |

Versions are compared in semantic version order, and a running version newer than every release counts as current.
The call is not metered through `IntegrationMetrics`.

Every part knows its own release, baked in at build time and never read from a runtime variable:

| Part | Where the version and commit live |
| --- | --- |
| Backend jar | Spring Boot's `build-info.properties`, from Maven properties the release workflow sets |
| Browser bundle | Vite constants `VITE_AXONIA_VERSION` and `VITE_AXONIA_REVISION` |
| Edge | a static `version.json` beside the bundle, served with `no-cache` |

The release date is the release commit's time, which is also the reproducible build's output timestamp, so the jar stays byte-for-byte reproducible.
Any build the release workflow did not make carries no version, reads `unreleased`, and never asks GitHub.

## Context

Before this decision nobody could tell which version a Self-hosted installation runs.
The version existed only as an OCI annotation on the published images, so neither the server, the edge nor the browser knew it.
A member filing a bug could not say what they run, and an operator could not see that an upgrade was due.

Releases are published on `axonia-dev/axonia`, so GitHub is already the authority on what exists, with nothing new to host.
Two alternatives were rejected.
A manifest polled from axonia.dev would add a hosted artefact to every release, and every poll would tell axonia.dev that an installation exists, which a security-minded customer may refuse.
Asking from the browser would need a CSP change, send every member's address to GitHub, and fail on corporate networks that block it.

The check runs in a customer's network, where egress may be slow, filtered or absent.
A slow GitHub must never slow the account menu or the About dialog, and an unreachable one must never show an error, hence the short timeouts, the hard per-caller bound and the fallback to the last good answer.

Integration metrics feed alerts about the installation's own integrations.
An air-gapped installation fails this call by design, and the dialog already says so to anyone who opens it, so counting those failures would raise an alert about a situation that is normal there.

A runtime environment variable could not carry the version: compose already uses `AXONIA_VERSION` to pick the image tag, and an operator-settable value could lie about what runs.

## Consequences

- Every member reads the running version in the account menu, and whether a newer release exists in the About dialog.
- An installation with no egress shows `Update check unavailable` and otherwise behaves exactly as before.
- GitHub sees one anonymous request per installation process at most every 6 hours after an answer, and at most every 10 minutes while asking fails, well inside its 60 unauthenticated requests per hour per address.
- An installation with no route to the internet fails every attempt and logs each failure, so its documentation tells it to set `AXONIA_UPDATE_CHECK=false`.
- Each replica holds its own cache, so a multi-replica installation may ask once per replica.
- An egress proxy is configured through the JVM's standard proxy properties in `JAVA_TOOL_OPTIONS`, as for any other outbound call.
- The browser can tell a tab opened before an upgrade from an edge and server that differ, by comparing its own version, `version.json` and the server's answer.

## Trade-offs

- A customer's network makes an outbound call nobody asked for by default; the opt-out variable and the anonymous request are the answer to that, and the configuration reference documents both.
- The answer may be up to 6 hours old, which is enough for a release cadence counted in weeks.
- GitHub's rate limit or an outage can leave a fresh installation with no answer at all until a later attempt succeeds.
