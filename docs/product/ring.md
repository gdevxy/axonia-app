# Product: Ring

- **Status:** Live - anybody who has signed in to axonia online can wear a ring around their avatar, change it, or take it off
- **Context:** `dev.axonia.ring` (backend) · `src/cloud/features/ring` (frontend)
- **Decision:** [[docs/adr/0066-axonia-online-is-free-and-collects-nothing]] · [[docs/adr/0032-a-person-is-an-isolation-scope]]
- **Updated:** 2026-12-29

## Purpose

An avatar is the one thing of a person that every page of a community shows.
This context lets that person make it a little more their own: a coloured ring, chosen freely and seen by everybody who sees the avatar.
It is decoration, and it says nothing about what the person did, holds or may do.

## Ubiquitous language

- **Ring** - the coloured band a person wears around their avatar, chosen from a catalogue of six: Gold, Violet, Teal, Ember, Steel and Fern.
  A catalogue rather than a free colour, so every ring stays visible in the light and the dark theme.
- **None** - wearing no ring.
  It is the first choice in the picker and the state of everybody who never chose.
- **Corner mark** - the small star in the ring's own colours, set into the lower right of the avatar and always drawn together with the ring.

## Capabilities

- **Choose a ring.** On the "Avatar ring" page of Account settings a person sees their own avatar and picks a ring or None.
  The avatar changes on the click, and returns to the earlier ring if the choice could not be saved.
- **Wear it everywhere.** The ring shows wherever the avatar does, in every community and every Organization, companies included.
- **Choose before belonging anywhere.** A person who belongs to no Organization has a ring like anybody else.

## Model & rules

- **A ring is free and open to everybody.** No role, permission, membership or Organization kind decides who may wear one.
- **One ring per person, not per Organization.** The same ring follows the person into every Organization, and it stays when they leave one or when one is closed.
- **A ring is kept until its wearer changes it.** Nothing expires it.
- **Everybody may see a ring, and only its wearer may change it.**
- **A ring never stands between a reader and a name.** It is hidden from assistive technology, and when rings cannot be loaded the avatars show without them.
- **A ring is personal data.** It is part of its wearer's own export and goes when their account is erased. That includes an account that goes with a deleted company.

## Boundaries

This context owns **the catalogue of rings and who wears which**.
It deliberately does **not** own:

- **The avatar inside the ring.** The picture and the name belong to [[docs/product/identity]].
- **Recognition.** A ring is a choice, not an award; what a person contributed and how it was appreciated belong to [[docs/product/participation-and-recognition]].
- **The Self-hosted edition.** A Self-hosted installation has no rings.
