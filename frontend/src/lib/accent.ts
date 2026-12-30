/**
 * WCAG relative luminance of a `#rrggbb`, which is what decides whether something is light or dark for the
 * purpose of putting one colour on another.
 */
export function relativeLuminance(hex: string): number {
  const value = hex.replace("#", "");
  const channel = (start: number): number =>
    parseInt(value.slice(start, start + 2), 16) / 255;
  const linear = (c: number): number =>
    c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  return (
    0.2126 * linear(channel(0)) +
    0.7152 * linear(channel(2)) +
    0.0722 * linear(channel(4))
  );
}

const READABLE = 4.5;
const LIGHT_INK = "#ffffff";
/** Near black on purpose: any lighter, and the middle hues hold 4.5:1 with neither ink. */
const DARK_INK = "#08040f";

/** The ink for words on a solid accent: white where white holds 4.5:1, dark everywhere else. */
export function accentForeground(hex: string): string {
  const onWhite = 1.05 / (relativeLuminance(hex) + 0.05);
  return onWhite >= READABLE ? LIGHT_INK : DARK_INK;
}
