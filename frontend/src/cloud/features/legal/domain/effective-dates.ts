/**
 * ISO date the current text of each legal document took effect, printed on it once it is
 * published (the imprint, still withheld, prints nothing yet). One date per document, so revising
 * one leaves every other document's date, and its readers, alone.
 *
 * Kept apart from legal-pages.ts because the documents read their date from here, and
 * legal-pages.ts imports the documents.
 */
export const EFFECTIVE_DATES = {
  privacy: "2027-01-01",
  terms: "2026-12-31",
  security: "2026-12-31",
  imprint: "2026-08-17",
} as const;

const BY_SLUG: ReadonlyMap<string, string> = new Map(
  Object.entries(EFFECTIVE_DATES),
);

export function effectiveDateOf(slug: string): string {
  const date = BY_SLUG.get(slug);
  if (date === undefined) {
    throw new Error(`No effective date for the legal document "${slug}"`);
  }
  return date;
}
