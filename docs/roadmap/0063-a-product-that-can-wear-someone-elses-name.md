# Roadmap: A product that can wear someone else's name

- **Status:** Idea
- **Stakeholders:** Leadership / Sponsor (primary, who has an opinion about what their engineers look at) · hub Owner (secondary) · Member (the one who actually sees the result)
- **Theme:** Enterprise / platform
- **Date:** 2026-08-18

## Problem / Opportunity

Everywhere axonia is not the community, axonia is axonia.
A community's own look and feel reaches its pages, its card and its mark ([[docs/product/hub]]), and stops at the edge of the community.
The application shell around it, every email the product sends, and the public page a link resolves to all carry the product's identity rather than the customer's.

For a Community of Practice living inside a company, that is a slightly odd fit.
The practice is the company's, the people are the company's, and the roundup that lands in an engineer's inbox on a Monday morning is from a vendor they have never heard of.
A company running practice across many teams generally expects an internal platform to look internal.

## Why it matters

For a company it is an adoption argument.
A tool that reads as the company's own gets used; one that reads as an outside service gets treated as an outside service, and a Community of Practice is fragile enough without its home page feeling like somebody else's.

Being honest about the size: this touches the application shell, every message [[docs/product/communication]] sends, the public preview, and probably the documentation surface.
It is an epic, not a feature, and it is worth writing down early precisely so that nobody smuggles a piece of it into a smaller item.

## Sketch

An organization can put its own identity on the surfaces that are currently the product's: the shell it works inside, the mail it sends on the organization's behalf, and the public face of what it publishes.

How far that goes is the whole question, and it is a spectrum rather than a switch.
At one end, a logo and a colour beside axonia's own.
At the other, a service that a member could reasonably believe their employer built, reached at the employer's own domain and sending from the employer's own address.

## Open questions

- **How far down the spectrum, and is there a line the product refuses to cross?**
  Removing every trace of the operator raises real questions about who a member thinks holds their data, which the privacy notice answers on the assumption that they know who we are.
- **Does mail move too?**
  Sending as the customer means their domain, their SPF and DKIM records, and a deliverability failure mode owned by somebody who cannot debug it.
  [[docs/product/communication]] currently sends from one place, and this would make the sender a per-organization fact.
- **Is a custom domain in or out?**
  It is the single most convincing part of white-labelling and by far the most infrastructure, since it reaches the edge, TLS issuance, the content security policy and the indexability allowlist.
- **Does the documentation surface follow?**
  A branded shell linking to a manual that is visibly a vendor's is a seam a company will notice immediately.

## Success signal

A company that stops asking whether the tool can look like theirs, because it does.
The observable version: a member inside a branded organization who never has cause to think about who operates the product, while the privacy notice still tells them plainly if they look.
