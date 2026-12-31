import { afterEach, expect, it } from "vitest";

import type { MapPalette } from "@/features/expertise/ui/map-colour";
import { mapPalette } from "@/features/expertise/ui/map-palette";

const TOKENS = [
  "--map-summit",
  "--map-muted",
  "--map-glyph",
  "--map-glyph-rim",
  "--primary",
];

const coloursOf = ({ summit, muted, glyph, chosen }: MapPalette) => [
  summit,
  muted,
  ...glyph,
  chosen,
];

afterEach(() => {
  for (const token of TOKENS) {
    document.documentElement.style.removeProperty(token);
  }
});

it("takes every colour from the theme the page is wearing", () => {
  for (const [index, token] of TOKENS.entries()) {
    document.documentElement.style.setProperty(
      token,
      `#${index.toString().repeat(6)}`,
    );
  }
  expect(coloursOf(mapPalette())).toStrictEqual(
    TOKENS.map((_, index) => `#${index.toString().repeat(6)}`),
  );
});

/** WebGL runs before the cascade has painted on the very first frame, and under a unit test there is no cascade at
 *  all. A palette of empty strings would draw every mark black. */
it("answers a whole palette where the theme has painted nothing", () => {
  for (const hex of coloursOf(mapPalette())) {
    expect(hex).toMatch(/^#[0-9a-f]{6}$/);
  }
});

/**
 * The one colour on the drawing that is not the map's own.
 *
 * A community publishes its accent as `--primary` on the root element for as long as it is the page
 * (`community-accent.ts`), so the mark a reader chose is drawn in the colour that community is already drawn in,
 * rather than in a pink the map keeps to itself.
 */
it("paints the chosen mark in the community's own accent", () => {
  document.documentElement.style.setProperty("--primary", "#abcdef");

  expect(mapPalette().chosen).toBe("#abcdef");
});
