import { readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

import { describe, expect, it } from "vitest";

import { slugify } from "@/components/mdx/slug";

// The frontend half of the category gate. The backend half (DataCategoryManifestTest) asserts every
// category any table declares appears in the manifest; this asserts the notice actually has a
// section for each entry. Together they mean a new kind of personal data cannot ship without the
// privacy notice gaining a section describing it.
//
// The limit, stated rather than implied: this proves the notice mentions every kind of personal data
// the database holds. It proves nothing about the accuracy of the purposes, legal bases, retention
// periods or the sub-processor list. Those are prose a human keeps true.
interface ManifestEntry {
  section: string;
  title: string;
}

// `new URL("../x", import.meta.url)` is a literal pattern Vite statically rewrites into a dev-server
// asset URL (http://localhost:.../@fs/...) even inside a vitest file, which then breaks
// `fileURLToPath` for any target outside the project root (the manifest lives at the repo root).
// Routing through `node:path` instead keeps this a plain filesystem read.
const here = dirname(fileURLToPath(import.meta.url));

describe("the privacy notice", () => {
  const manifest = JSON.parse(
    readFileSync(
      resolve(here, "../../../../../../personal-data-categories.json"),
      "utf8",
    ),
  ) as ManifestEntry[];

  const notice = readFileSync(resolve(here, "../content/privacy.mdx"), "utf8");

  const headingSlugs = [...notice.matchAll(/^## (.+)$/gm)].map((match) =>
    slugify(match[1] ?? ""),
  );

  it.each(manifest)("has a section for $title", ({ section, title }) => {
    expect(headingSlugs).toContain(section);
    expect(notice).toContain(title);
  });

  it("declares at least one section, so a broken heading regex cannot pass vacuously", () => {
    expect(headingSlugs.length).toBeGreaterThan(0);
  });
});
