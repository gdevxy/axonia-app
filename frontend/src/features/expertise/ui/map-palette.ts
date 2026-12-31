import type { MapPalette } from "@/features/expertise/ui/map-colour";

/** Tokens rather than constants, because the two themes want opposite things of the same colours. */
const TOKENS = [
  "--map-summit",
  "--map-muted",
  "--map-glyph",
  "--map-glyph-rim",
  // Not one of the map's own: a community publishes its accent as `--primary` on the root element for as long as
  // it is the page, and the mark a reader chose is drawn in the colour that community is already drawn in.
  "--primary",
] as const;

/** The dark theme's own values, substituted where the cascade has not painted yet or under a test with none at all. */
const UNTHEMED: Record<(typeof TOKENS)[number], string> = {
  "--map-summit": "#ffffff",
  "--map-muted": "#605a74",
  "--map-glyph": "#f4f1fb",
  "--map-glyph-rim": "#0b0812",
  "--primary": "#ff5c97",
};

/** WebGL reads no cascade, so the whole palette is resolved against the live theme once per layer the renderer
 *  builds, never per vertex. */
export function mapPalette(): MapPalette {
  const style = globalThis.getComputedStyle(document.documentElement);
  const read = (token: (typeof TOKENS)[number]) => {
    const painted = style.getPropertyValue(token).trim();
    return painted === "" ? UNTHEMED[token] : painted;
  };

  return {
    summit: read("--map-summit"),
    muted: read("--map-muted"),
    glyph: [read("--map-glyph"), read("--map-glyph-rim")],
    chosen: read("--primary"),
  };
}
