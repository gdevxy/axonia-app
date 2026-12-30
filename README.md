# axonia

axonia is the home of software engineering communities of practice: their communities, events and sessions, the knowledge they share, and the expertise of their members.
It is open source, and free in both of its editions:

- **Online, at [axonia.dev](https://axonia.dev).** Nothing to install: sign in, start a community, invite people.
- **Self-hosted, on a company's own servers.** Members sign in through the company's own OpenID Connect identity provider, and every piece of data stays in the company's own database and storage.

## Install the Self-hosted edition

[`docs/selfhosted/`](docs/selfhosted/README.md) is the operator's guide: what an installation needs, installing it with Docker Compose or the Helm chart, configuration, identity providers, storage, backup and upgrading.

Each [release](https://github.com/gdevxy/axonia-app/releases) publishes two images and a Helm chart:

- `ghcr.io/gdevxy/axonia-backend:<version>`
- `ghcr.io/gdevxy/axonia-edge:<version>`
- `oci://ghcr.io/gdevxy/charts/axonia`

## Build from source

| Part | Directory | Needs |
| --- | --- | --- |
| Backend, both editions | `backend/` | Java 26, Docker for its tests |
| Frontend, both editions | `frontend/` | Node 26, pnpm |
| Edge of axonia.dev, a Cloudflare Worker | `edge/` | Node 26, pnpm |
| Edge of the Self-hosted edition, a Node server | `selfhosted-edge/` | Node 26, pnpm |
| Compose file and Helm chart | `deploy/` | Docker, or Kubernetes with Helm |

[`deploy/dev/README.md`](deploy/dev/README.md) runs the whole Self-hosted edition on one machine, built from this repository.
[`CONTRIBUTING.md`](CONTRIBUTING.md) gives every part's checks and explains how a change lands.

## How it is built and why

- [`docs/product/`](docs/product/) says what each part of axonia does today.
- [`docs/adr/`](docs/adr/) records the decisions behind it, superseded ones included.
- [`docs/roadmap/`](docs/roadmap/roadmap.md) holds the ideas, shipped or not. It is no promise.

## Help and security

Questions, bugs and ideas go to the [issues](https://github.com/gdevxy/axonia-app/issues).
A vulnerability is reported privately, as [`SECURITY.md`](SECURITY.md) says.
Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).

## License

axonia is licensed under the [Apache License, Version 2.0](LICENSE).
The name "axonia" and its logo are trademarks and not part of that license: [`TRADEMARKS.md`](TRADEMARKS.md) says how they may be used.
