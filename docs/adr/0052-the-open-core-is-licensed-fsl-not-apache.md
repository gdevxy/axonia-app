# ADR-0052: The open core is licensed FSL-1.1-ALv2, not Apache-2.0

- **Status:** Superseded by [[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0]]
- **Date:** 2026-09-26
- **Scope:** Repository-wide (the licence of the code ADR-0050 exports to the public repository)
- **Supersedes:** the licence and contribution parts of [[docs/adr/0050-axonia-is-open-core-and-the-cloud-edition-is-built-on-it]]; everything else in ADR-0050 stands
- **Roadmap:** [[docs/roadmap/0102-a-copy-that-never-leaves-the-building]]

## Decision

**The open core is published under the Functional Source License, version 1.1, with Apache-2.0 as the future licence (FSL-1.1-ALv2).**
It is source-available, not open source: FSL is not an OSI-approved licence, and axonia's public text never calls the project open source.
The public repository describes it as Fair Source, the category FSL belongs to.

What FSL permits and forbids, in its own terms:

| | |
| --- | --- |
| Permitted | Any purpose other than a Competing Use, explicitly including internal use and access, non-commercial education, non-commercial research, and professional services provided to a licensee using the software |
| Forbidden | A Competing Use: making the software available to others in a commercial product or service that substitutes for it, substitutes for another product or service the licensor offers using it, or offers the same or substantially similar functionality |
| After two years | Each released version is irrevocably licensed under Apache-2.0 on the second anniversary of its release |
| Trade marks | No rights to the name or logo beyond identifying the origin |
| Patents | A patent licence for permitted use |

A company self-hosting axonia for its own people is internal use and is permitted without asking.
Hosting axonia as a service for others, for money, is not permitted until the version in question turns two.

**Outside contributions require a contributor licence agreement.**
The CLA grants the licensor a broad, perpetual, irrevocable licence to the contribution, including the right to relicense it, and does not assign copyright.
A company whose employees contribute signs the corporate variant.
The Developer Certificate of Origin that ADR-0050 chose is dropped: it certifies provenance but grants nothing beyond the project's own licence.

**The edition ADR-0050 called the Open edition is the Self-hosted edition.**
"Open" would read as a claim to be open source, which an FSL licence cannot back, so the name says what the edition is rather than how it is licensed.
The rename is applied in ADR-0050 and ADR-0051 as a change of name only, since neither decision changes: their text says Self-hosted edition, and the build units and paths follow (`selfhosted-app`, `selfhosted-edge`, `docs/selfhosted/`).
"Open core" keeps its name, because it names the published code, whose source is open to read.

## Context

ADR-0050 chose Apache-2.0 the same day, on two arguments, and both were weaker than they were written.

It argued that only an open source licence lets a company adopt axonia without a contract.
What allows it is that the company uses freely licensed software, with no agreement and no money changing hands.
FSL delivers that exactly: internal use is a permitted purpose, with nothing to sign.

It argued that a governance review is likely to classify any licence that is not OSI-approved as proprietary.
That was stated as likely without evidence.
Large companies run source-available software internally under FSL, the Business Source License and the Elastic License as a matter of course, and whether a licence is acceptable is decided by the adopting company's own policy, which the edition's runbook now asks about FSL directly.

What decided the reversal is that a licence is a one-way door.
Code released under Apache-2.0 stays usable by anyone under Apache-2.0 forever; a licensor can restrict only future versions, which is what Elastic, HashiCorp and others were reduced to after hosted copies of their products appeared.
Code released under FSL can be relicensed more permissively at any time, and FSL does it automatically after two years.
Choosing the permissive licence first spends that option at the moment the least is known about what the product will become, and it would let anyone resell the product.

AGPL-3.0 was reconsidered and rejected again.
It does not forbid a competing service, it only obliges the competitor to publish its changes, so it does not meet that concern.
It would also need a contributor licence agreement for the same reason FSL does, and many corporate policies restrict it.

The Elastic License 2.0 forbids providing the software as a managed service, which also meets the concern.
FSL was chosen over it because each FSL version becomes Apache-2.0 after two years, which is a credible commitment to self-hosting companies that the licensor will not use the licence against them later, and because FSL's permitted purposes name internal use explicitly.

The CLA is needed because FSL runs in both directions.
A contribution licensed to axonia under FSL would forbid axonia a Competing Use of that contribution, and the Cloud edition is, by definition, a commercial service offering the same functionality.
Without a broader grant, no outside contribution could ship in the Cloud edition.

## Consequences

- The public repository carries `LICENSE` as the FSL-1.1-ALv2 text with the year and the licensor filled in, and its README states the licence, what counts as a Competing Use, and the two-year conversion.
- Every release notes the date its code becomes Apache-2.0.
- Pull requests are gated on a signed CLA, collected by a GitHub app, instead of a DCO sign-off.
- A company's licence review is asked whether FSL-1.1-ALv2 is acceptable for internal self-hosted use, instead of whether Apache-2.0 is approved.
- Nothing already exported changes, because nothing has been exported.

## Trade-offs

- **Not open source.** Some developers and some companies will not touch software that is not OSI-approved, and the project gives up the label and the goodwill that comes with it.
- **A CLA discourages contributions.** Signing one is friction, and some employers refuse corporate CLAs outright.
  Accepted, because contributions that cannot ship in the Cloud edition would fork the product in all but name.
- **A company's policy may still reject FSL.** The fallback, in order, is AGPL-3.0 and then Apache-2.0, each recorded by a new ADR, because adoption is worth more than the protection.
- **"Open core" can still be read as open source.** It is kept as the internal name of the published code; public text says source-available.
