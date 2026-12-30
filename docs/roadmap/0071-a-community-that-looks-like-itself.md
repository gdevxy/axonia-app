# Roadmap: A community that looks like itself

- **Status:** Shipped
- **Extends:** [[docs/roadmap/0014-community-look-and-feel]]
- **Stakeholders:** CoP Leader / Organizer (primary, the person whose effort is currently wasted) · Member (secondary, the audience that never sees it)
- **Theme:** Motivation & participation (community identity & belonging)
- **Date:** 2026-08-31

## Problem / Opportunity

[[docs/roadmap/0014-community-look-and-feel]] gave an Organizer three things: a badge, a hero image, and an accent colour.
The product then does almost nothing with any of them.

The hero is a 160px letterbox.
A normal photograph is 4:3 or 3:2, so that frame shows under a third of what was uploaded, and it picks which third by centring blindly.
On a real community today that band lands on empty sky and clips the subject at the neck.
The Organizer chose a photograph; the product cropped it with an algorithm that was never told what the picture is about.

The accent colour is worse.
It is set in exactly one component and read by exactly one other.
Past the bottom edge of the hero card it does not exist.
Walk one screen into a community somebody has invested in and it is indistinguishable from a community nobody has touched.

So the identity surface is not merely small, it is inert.
The knobs exist and they reach nothing.

## Why it matters

Most of this is a defect rather than a feature, and saying so honestly is what makes it worth doing first.
An Organizer who picks a good photograph and gets a strip of sky back has been let down by the product, not by their choice.
That is a broken promise on the one capability the product already told them they had.

Beyond the repair, the value is the same one 0014 argued and should not be inflated past it.
Identity and belonging are participation levers, and a space that feels owned is a leading indicator that a Leader is investing.
It is not an engagement number and it will not revive a dead community.
The defensible claim is that effort an Organizer already spent stops being thrown away.

Everything here is derivation, composition and reach applied to pictures the Organizer already gave.

## Sketch

Three moves, in the order they should land.

**Give the crop an owner.**
A focal point stored per image, set by dragging the picture inside its frame, for the hero and the badge alike.
No photograph anyone uploads matches the frame it lands in, so the crop is a decision the product makes every time and currently hands to nobody.

**Compose the card.**
Today the card is two unrelated slabs: a photo strip, a hard seam, a flat panel.
The card should read as one object, the badge and the name and the motto should get the scale they are worth, and the member count should read as people rather than as a digit.
The colour that joins the halves is the accent the Organizer already picked, not a colour extracted from their photograph: one colour story per community, and the ring, the chip, the live signal and the wash all say the same thing.
A community that has set no accent falls back to its kind's hue, which is drawn from the same eight colours the picker offers.
A community with no image keeps a clean, quiet card.

**Let the accent reach the community.**
The accent should follow a member through the whole community shell as a signal: what is active, what is a section, what belongs to this place.
It should never become the ground the product is drawn on.
The shell already holds the community, so the reach is cheap; the restraint is the design work.

The card also gains one live signal, so it says the community is alive rather than merely decorated.
The community overview already reads the events context, so this is a second reader of a query the page has open, not a new dependency between contexts.

It carries a working focal-point control and the side-by-side that settled the direction.

## Open questions

- **How strong is the wash, per surface?** Settled.
  This is the one that will actually go wrong.
  An accent is saturated by definition, where a colour derived from a photograph is muted, so the same mix percentage lands very differently.
  Tuned against a muted colour and then driven by a real accent, the page-level wash tipped straight into the saturated treatment this item explicitly rejected.
  The prototype's settled values are roughly a third of the first attempt, and they need checking against a light theme and against all eight palette colours, not just one.
  The shipped values live in `community-accent.ts` and `CommunityShell.tsx`, and were checked against all eight palette colours in both the light and dark theme.
- **What does the accent tint, exactly?** Settled.
  0014 left "which surfaces does the accent tint without fighting the design system" open, and letting the accent reach the shell makes it load-bearing.
  The mechanism is `accentVariables` remapping `--primary` (and `--primary-strong`, `--primary-foreground`) to the community's colour for the whole community subtree: that single remap is what lights the active rail item and marks the section headers, and it necessarily recolours every Button, Switch, Select and `text-primary` link inside a community too, since they all read `--primary`.
  On top of that, three places read `--community-accent` directly rather than going through `--primary`: a wash at the top of the page, the badge ring, and the live "next session" signal.
  It is deliberately not applied to panel backgrounds, panel borders, or the rail background: that treatment was built, tested against all eight palette colours, and rejected, because it survives a flattering accent and falls apart on a saturated one.
  The `color-mix` treatment against surface tokens, as `KindBadge` and `MembershipChip` already do, with `accentForeground` reserved for solid fills, is what 0014 left open.
  The check that answers the question rather than assuming it: run in the browser across all eight palette accents in both the light and dark theme, the rail, panel and ground colours came back byte-identical for every accent, while the wash, the active rail item and the recoloured controls were the only things that varied.
- **Whose faces, and how many.** Settled.
  A cap is required.
  Whether the overflow needs its own marker is doubtful when the member count is already stated beside it, and which members earn the visible slots (newest, organizers, most active) is a product choice, not a rendering one.
  The answer is the community's newest members, capped at five, with no `+N` marker: the member count is already stated beside the facepile, so a second count would only repeat it.
- **What happens to a focal point when the image is replaced.** Settled.
  It belongs to the image, not to the community, and a stale one is worse than none.
  Replacing or removing an image clears its focal point in the same act, because the point describes that image and cannot describe a different one by accident.
- **Is a taller banner right on a phone?** Settled.
  Height is the lever that gives the photograph back, and it is also the lever that pushes everything below the fold on a small screen.
  A fixed ratio was not right on a phone: the banner is `3/2` on a phone and widens to `32/9` from `sm` up, so a small screen keeps more of the photograph's height instead of pushing the identity below the fold.
- **Does a soft image deserve a word at upload?**
  Dimensions are never checked today.
  It is a much smaller problem than the crop, and it may still be worth one honest sentence in the uploader rather than a rejection.

## Success signal

Organizers reposition their hero, which is the observable admission that the default crop was wrong.
Community homes stop being interchangeable: someone landing on two different communities can tell, without reading the name, that they are in different places.
A behaviour change on both sides, rather than a number attached to branding.
