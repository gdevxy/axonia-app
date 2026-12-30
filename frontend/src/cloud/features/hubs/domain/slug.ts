// Display-only mirror of the backend's shared Slugs.slugify (dev.axonia.Slugs) so the
// create dialog can preview `axonia.dev/c/<slug>` live. The backend derivation is
// authoritative — this must stay behaviorally identical, not merely similar.
export function hubSlug(name: string): string {
  // Non-alnum runs already collapse to a single "-" below, so at most one leading/
  // trailing dash can remain — trimmed with plain string ops (a trailing `-+$` regex
  // trips eslint's sonarjs/slow-regex check even though it can't backtrack here).
  let slug = name
    .normalize("NFD")
    .replace(/\p{M}+/gu, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-");
  if (slug.startsWith("-")) slug = slug.slice(1);
  if (slug.endsWith("-")) slug = slug.slice(0, -1);
  return slug === "" ? "hub" : slug;
}
