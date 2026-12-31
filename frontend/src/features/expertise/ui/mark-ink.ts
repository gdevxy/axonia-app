/**
 * What a mark is drawn in.
 *
 * Apart from `stream-paint.ts`, which paints the bands, because this answers the opposite question: not what
 * colour a place is, but what stays readable standing on it.
 */
import {
  ACCENT_DIM,
  cast,
  type MapPalette,
  mix,
  type Rgb,
  toChannels,
  toRgb,
} from "@/features/expertise/ui/map-colour";
import { relativeLuminance } from "@/lib/accent";

/** A mark's two colours: the glyph itself, and the rim drawn behind it in the opposite value. */
export interface MarkInk {
  ink: Rgb;
  halo: Rgb;
}

/**
 * What every mark on the drawing is painted in.
 *
 * One fixed pair for all: in its own band's colour a mark comes back at about 1.2 to 1 against that band, where
 * something a reader has to find and click needs 3. The rim is what makes it legible on any colour. Which way round
 * the pair goes is the theme's.
 */
export function markInk(palette: MapPalette): MarkInk {
  return {
    ink: toRgb(cast(palette.glyph[0])),
    halo: toRgb(cast(palette.glyph[1])),
  };
}

/**
 * What the one mark a reader chose is painted in.
 *
 * The inside changes and the rim stays, since the rim is what holds a glyph off whatever is under it. The colour is
 * the community's own accent, which no group is ever drawn in. An accent is one hue for both themes, so the rim is
 * the one of the theme's pair further from it: a dark accent rimmed in near-black would be a hole on a dark page.
 */
export function chosenInk(palette: MapPalette): MarkInk {
  const lit = relativeLuminance(palette.chosen);
  const rim = palette.glyph.reduce((furthest, hex) =>
    Math.abs(relativeLuminance(hex) - lit) >
    Math.abs(relativeLuminance(furthest) - lit)
      ? hex
      : furthest,
  );
  return { ink: toRgb(cast(palette.chosen)), halo: toRgb(cast(rim)) };
}

/** A mark the reading is not about: set back towards the muted colour, never erased, so the reader still sees that
 *  there is something there. */
export function setBack(colour: Rgb, palette: MapPalette): Rgb {
  return toRgb(mix(toChannels(colour), cast(palette.muted), ACCENT_DIM));
}
