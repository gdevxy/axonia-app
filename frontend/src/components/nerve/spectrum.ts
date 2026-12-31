const FIRST_HUE = 192;
const HUE_RANGE = 212;

export type Rgb = readonly [number, number, number];

function hslToRgb(hue: number, saturation: number, lightness: number): Rgb {
  const turn = ((hue % 360) + 360) % 360;
  const channel = (offset: number) => {
    const k = (offset + turn / 30) % 12;
    return (
      lightness -
      saturation *
        Math.min(lightness, 1 - lightness) *
        Math.max(-1, Math.min(k - 3, 9 - k, 1))
    );
  };
  return [channel(0), channel(8), channel(4)];
}

/** A strand's colour: its place on one arc from cyan over violet to amber. */
export function strandRgb(index: number, count: number, dark: boolean): Rgb {
  const place = count < 2 ? 0.6 : index / (count - 1);
  const hue = FIRST_HUE + place * HUE_RANGE;
  return dark ? hslToRgb(hue, 0.95, 0.68) : hslToRgb(hue, 0.8, 0.4);
}

export function strandColor(
  index: number,
  count: number,
  dark: boolean,
): string {
  const [red, green, blue] = strandRgb(index, count, dark).map((value) =>
    Math.round(value * 255),
  );
  return `rgb(${red} ${green} ${blue})`;
}

/** For what reads no `rgb()`, such as a WebGL scene. */
export function strandHex(index: number, count: number, dark: boolean): string {
  const channels = strandRgb(index, count, dark).map((value) =>
    Math.round(value * 255)
      .toString(16)
      .padStart(2, "0"),
  );
  return `#${channels.join("")}`;
}
