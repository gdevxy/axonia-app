/**
 * What the stream is painted in: how solid a band is, and what colour it takes.
 */
import * as THREE from "three";

import { dimAccent } from "@/features/expertise/ui/map-colour";
import { mapPalette } from "@/features/expertise/ui/map-palette";

export const BAND_OPACITY = 0.52;
export const EDGE_OPACITY = 0.85;

/** A band a reading is not about keeps its shape - the history is still the history - and gives up its weight. */
export const DIM_OPACITY = 0.3;

/** The colour a group is drawn in, by its place in the list, as `#rrggbb`. */
export type ColourOf = (slot: number) => string;

export function bandColour(hex: string, lit: boolean): THREE.Color {
  if (lit) return new THREE.Color(hex);
  const { r, g, b } = dimAccent(hex, mapPalette());
  return new THREE.Color().setRGB(r, g, b, THREE.SRGBColorSpace);
}

/** One vertex's paint, as an RGBA attribute holds it: the colour in the renderer's working space, and how solid. */
type Rgba = readonly [number, number, number, number];

/** What a band, or its edge, is painted in when it is lit and when it is set back. */
export interface BandShades {
  lit: Rgba;
  back: Rgba;
}

const rgbaOf = (colour: THREE.Color, alpha: number): Rgba => [
  colour.r,
  colour.g,
  colour.b,
  alpha,
];

/** Both the band's fill and its edge, resolved out of the theme once, when the band is built. */
export function bandShades(hex: string): {
  fill: BandShades;
  edge: BandShades;
} {
  const accent = bandColour(hex, true);
  const dim = bandColour(hex, false);
  return {
    fill: { lit: rgbaOf(accent, BAND_OPACITY), back: rgbaOf(dim, DIM_OPACITY) },
    edge: { lit: rgbaOf(accent, EDGE_OPACITY), back: rgbaOf(dim, DIM_OPACITY) },
  };
}
