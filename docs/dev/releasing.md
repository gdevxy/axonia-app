# Releasing the Self-hosted edition

- **Scope:** Repository-wide.
  One run of `.github/workflows/release.yml` publishes both images, the Helm chart and the GitHub release.
- **Decision:** [[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0]]
- **Updated:** 2026-12-30

A release publishes the Self-hosted edition only.
axonia.dev is deployed by every green push to `main` and is not affected.

## Choose the version

- Versions follow Semantic Versioning, as `docs/selfhosted/upgrading.md` promises: only a major release may need a change to an installation's configuration.
- The first release from this repository is `0.9.0`, and it has to be typed.
  After that, an empty field raises the latest release's patch by one, and a typed version must be newer than the latest release.
- `deploy/helm/axonia/Chart.yaml` stays at `0.0.0`: the run packages the chart with the version it releases.

## Release

1. Wait until CI is green on the newest commit of `main`; the run refuses a commit CI has not passed on.
   After a merged Dependabot pull request the newest commit has no CI run of its own, so push a commit first.
2. Open Actions, Release, Run workflow, keep `main`, type the version and start it.
3. If the run fails half way, use Re-run on that same run, so it stays on the same commit.
   It keeps what it already published and adds the rest.
   A version is published once, so a mistake found later is fixed by a new version.
4. Read the release's notes on GitHub.
   Where an installation has to do something, add it to them and to `docs/selfhosted/upgrading.md`.

## Once, after the first release

A new package on GitHub is private.
In the account's Packages, open `axonia-backend`, `axonia-edge` and `charts/axonia`, set each to public, and check that it is linked to this repository.
Then pull one image without being signed in to the registry:

```sh
docker logout ghcr.io
docker pull ghcr.io/gdevxy/axonia-backend:0.9.0
```

## Test what was published

CI tests each commit from source, so test here what only a published release can show.

A new installation, on a machine that holds no axonia data:

- Install with Docker Compose as `docs/selfhosted/install.md` says, and with the chart from `oci://ghcr.io/gdevxy/charts/axonia` in a test cluster.
- Sign in as a member of the Owner group: the settings show the Owner role.
- Create a community and a session, and upload an image.
- About axonia in the account menu names the version just released.

An update, on an installation of the version before that holds some data:

- Back it up (`docs/selfhosted/backup.md`), then follow `docs/selfhosted/upgrading.md` as written.
  For `0.9.0` this includes the section on the new address.
- Sign in again: the communities, sessions and images are still there.
- About axonia names the new version, and an installation left on the version before is told about it.
  Installations up to 0.8 ask the old address, so they are not told about `0.9.0` by this repository.
