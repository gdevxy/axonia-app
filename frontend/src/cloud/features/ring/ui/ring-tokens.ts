import type { CSSProperties } from "react";

import type { Ring } from "../domain/ring";

/** Each ring's two conic-gradient colour stops, named by CSS custom property rather than by
 *  hex value: the actual colours (and the dark-theme override) live once in `globals.css`, so
 *  `MemberAvatar` never has to know a hex code or which theme is active. */
export const RING_STOPS: Record<Ring, readonly [string, string]> = {
  GOLD: ["var(--ring-gold-a)", "var(--ring-gold-b)"],
  VIOLET: ["var(--ring-violet-a)", "var(--ring-violet-b)"],
  TEAL: ["var(--ring-teal-a)", "var(--ring-teal-b)"],
  EMBER: ["var(--ring-ember-a)", "var(--ring-ember-b)"],
  STEEL: ["var(--ring-steel-a)", "var(--ring-steel-b)"],
  FERN: ["var(--ring-fern-a)", "var(--ring-fern-b)"],
};

const RING_MASK =
  "linear-gradient(#000 0 0) content-box, linear-gradient(#000 0 0)";

/** What makes the ring an actual ring rather than a disc behind the avatar: the mask keeps the
 *  border-box and drops the content box, leaving only the frame.
 *
 *  Load-bearing rather than tidy. An avatar is not reliably opaque - the presenter stack's is
 *  `bg-primary/10` - so a filled disc composites through its face and the whole avatar takes the
 *  ring's hue, which is what shipped and what this replaces. Nothing is painted inside the
 *  avatar's own box now, so a ringed avatar reads exactly as an unringed one plus a frame. */
export function maskedRingStyle(ring: Ring, width: string): CSSProperties {
  const [stopA, stopB] = RING_STOPS[ring];
  return {
    background: `conic-gradient(${stopA}, ${stopB}, ${stopA})`,
    padding: width,
    WebkitMask: RING_MASK,
    mask: RING_MASK,
    WebkitMaskComposite: "xor",
    maskComposite: "exclude",
  };
}
