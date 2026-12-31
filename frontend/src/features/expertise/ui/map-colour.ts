/** A colour in sRGB, each channel 0 to 1, which is the space the hex tokens and the atlas are already written in. */
export interface Rgb {
  r: number;
  g: number;
  b: number;
}

export type Channels = readonly [number, number, number];

/** What the bands and marks are drawn in, each `#rrggbb`, read from the theme: see `map-palette.ts`. */
export interface MapPalette {
  /** What a ring is carried towards, away from the page behind it. */
  summit: string;
  /** Where a colour the picture is not about is set aside to. */
  muted: string;
  /** What a mark is drawn in: the glyph, then the rim behind it. One pair for all of them - see `mark-ink.ts`. */
  glyph: readonly [string, string];
  /** What the one mark a reader chose is drawn in, keeping the rim of the rest: the community's own accent. */
  chosen: string;
}

export function mix(a: Channels, b: Channels, k: number): Channels {
  return [
    a[0] + (b[0] - a[0]) * k,
    a[1] + (b[1] - a[1]) * k,
    a[2] + (b[2] - a[2]) * k,
  ];
}

/** `#rrggbb`, which is the only form the tokens are written in; anything else is black. */
export function cast(hex: string): Channels {
  if (!/^#[0-9a-f]{6}$/i.test(hex)) return [0, 0, 0];
  const packed = Number.parseInt(hex.slice(1), 16);
  return [(packed >> 16) & 255, (packed >> 8) & 255, packed & 255];
}

export function toRgb([r, g, b]: Channels): Rgb {
  return { r: r / 255, g: g / 255, b: b / 255 };
}

export function toChannels({ r, g, b }: Rgb): Channels {
  return [r * 255, g * 255, b * 255];
}

/** How far what the picture is not about is carried towards the muted colour: set aside, never erased. */
export const ACCENT_DIM = 0.76;

export function dimAccent(hex: string, palette: MapPalette): Rgb {
  return toRgb(mix(cast(hex), cast(palette.muted), ACCENT_DIM));
}
