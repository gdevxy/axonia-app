import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

import { describe, expect, it } from "vitest";

// This compares declarations, not build output: it greps the Worker's own source and the frontend
// declarations as text, it never runs the build and never reads dist/. What it catches: the
// sitemap and the Worker's indexable set drifting from legal-pages.ts, the actual source of truth
// for which legal documents exist and are published; and public-pages.ts silently switching from
// deriving its legal entries off LEGAL_PAGES to hand-listing them, which would let it drift from
// legal-pages.ts without any of the other assertions here noticing. What it does not catch is the
// render silently failing to match a declared target - that is prerender.mjs's own job, via its
// mustContain and shell-rewrite assertions, which fail the build loudly rather than shipping a
// page a crawler cannot read.
//
// The list below is the LIVE slugs, and imprint is not among them: it is withheld from the public
// surface until CONTROLLER.address is real. Adding it back here is one step of the checklist in
// frontend/src/cloud/features/legal/domain/legal-pages.ts, not a fix to apply on its own.
//
// This lives in its own file, not index.test.ts, because it needs Node's fs/url modules and
// index.test.ts is typechecked by the main tsconfig, which deliberately has no @types/node. The
// fileURLToPath(new URL(...)) pattern below is deliberate here, not a violation of the frontend's
// import.meta.dirname rule: edge/ has no jsdom, so import.meta.url resolves to a real file URL.
describe("legal pages", () => {
  it("keeps the indexable set, the sitemap and legal-pages.ts's published documents in agreement", () => {
    const read = (relative: string) =>
      readFileSync(fileURLToPath(new URL(relative, import.meta.url)), "utf8");

    const sitemap = read("../../frontend/public/sitemap.xml");
    const worker = read("./index.ts");
    // The declaration itself, read as text: edge/ bundles independently and cannot import it.
    const declared = read("../../frontend/src/cloud/public-pages.ts");
    const legal = read("../../frontend/src/cloud/features/legal/domain/legal-pages.ts");

    for (const slug of ["privacy", "terms", "security"]) {
      expect(sitemap).toContain(`https://axonia.dev/legal/${slug}`);
      expect(worker).toContain(`"/legal/${slug}"`);
      expect(legal).toContain(`slug: "${slug}"`);
    }

    // public-pages.ts must still derive its legal entries from LEGAL_PAGES rather than hand-listing
    // them - that derivation, not a per-slug literal, is what keeps it from drifting out of step
    // with legal-pages.ts as documents are published or withdrawn.
    expect(declared).toContain("LEGAL_PAGES.filter((page) => page.published)");

    // The withheld page must be absent from the sitemap and the Worker, not merely unmentioned
    // above: a loop over two slugs passes just as happily when a third has been quietly re-added.
    // And the reason has to be pinned to the imprint specifically: legal-pages.ts already has two
    // published entries, so a bare "published: false" substring would prove only that the string
    // exists somewhere in the file, not that it belongs to the imprint's entry.
    expect(sitemap).not.toContain("https://axonia.dev/legal/imprint");
    expect(worker).not.toContain('"/legal/imprint"');
    expect(legal).toMatch(/slug: "imprint"(?:(?!slug: ")[\s\S])*?published: false/);
  });
});
