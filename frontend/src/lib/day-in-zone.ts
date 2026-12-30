import { viewerZone } from "@/lib/zones";

const formats = new Map<string, Intl.DateTimeFormat>();

function formatFor(
  locale: string,
  options: Intl.DateTimeFormatOptions,
): Intl.DateTimeFormat {
  const key = `${locale} ${JSON.stringify(options)}`;
  const known = formats.get(key);
  if (known !== undefined) return known;
  const format = new Intl.DateTimeFormat(locale, options);
  formats.set(key, format);
  return format;
}

/**
 * The day an instant falls on, on the clock that governs it: the zone of the series, or the
 * reader's own for a session that belongs to none.
 */
export function dayInZone(
  iso: string,
  zone: string | null,
  locale: string,
  parts: Intl.DateTimeFormatOptions,
): string {
  return formatFor(locale, {
    ...parts,
    timeZone: zone ?? viewerZone(),
  }).format(new Date(iso));
}

/** The year of that same day. */
export function yearInZone(iso: string, zone: string | null): number {
  return Number(dayInZone(iso, zone, "en", { year: "numeric" }));
}
