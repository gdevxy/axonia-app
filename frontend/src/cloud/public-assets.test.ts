/// <reference types="node" />
import { readFileSync } from "node:fs";
import { join } from "node:path";

import { describe, expect, it } from "vitest";

import { PUBLIC_PAGES } from "@/cloud/public-pages";
import { STORAGE_KEY } from "@/theme/ThemeProvider";

// Not new URL(..., import.meta.url): under this repo's jsdom vitest setup, import.meta.url
// is a dev-server URL, so any relative resolution against it lands on http://localhost:3000/...
// instead of the real file. import.meta.dirname is the actual filesystem directory.
const readPublic = (name: string): string =>
  readFileSync(join(import.meta.dirname, "../../public", name), "utf8");

const readRoot = (name: string): string =>
  readFileSync(join(import.meta.dirname, "../..", name), "utf8");

describe("robots.txt", () => {
  const robots = readPublic("robots.txt");

  // The trap this guards: robots.txt group matching is most-specific-wins, so a crawler with
  // its own User-agent group ignores the * group entirely. Adding "User-agent: GPTBot" as a
  // friendly welcome would silently exempt it from every Disallow below.
  it("declares exactly one user-agent group", () => {
    expect(robots.match(/^User-agent:/gim) ?? []).toHaveLength(1);
  });

  it("welcomes every crawler through that one group", () => {
    expect(robots).toMatch(/^User-agent: \*$/m);
  });

  it("keeps the credential-bearing routes out of every crawl", () => {
    expect(robots).toMatch(/^Disallow: \/invite\/$/m);
  });

  it("points at the sitemap by absolute URL", () => {
    expect(robots).toContain("Sitemap: https://axonia.dev/sitemap.xml");
  });
});

describe("sitemap.xml", () => {
  // Derived from PUBLIC_PAGES rather than hardcoded, so this is not a fifth copy of the slug
  // list to drift. Two other checks keep the rest in line: edge/src/index.test.ts pins the
  // Worker's INDEXABLE_PATHS per path (it hits the handler directly and asserts each legal path
  // is left indexable), and edge/src/legal-pages.test.ts compares this sitemap against
  // PUBLIC_PAGES's declared targets.
  it("advertises exactly the pages declared public, and nothing else", () => {
    const locations =
      readPublic("sitemap.xml").match(/<loc>[^<]+<\/loc>/g) ?? [];
    expect(locations).toEqual(
      PUBLIC_PAGES.map((page) => `<loc>https://axonia.dev${page.path}</loc>`),
    );
  });

  it("omits the withheld imprint, whose controller address is still a placeholder", () => {
    expect(readPublic("sitemap.xml")).not.toContain("/legal/imprint");
  });
});

describe("og-card.png", () => {
  // A PNG's IHDR chunk starts at byte 16: width and height are the next two big-endian
  // uint32s. Reading them is how a wrongly sized card stops being committable by hand.
  it("is exactly 1200x630, the size every unfurler expects", () => {
    const png = readFileSync(
      join(import.meta.dirname, "../../public", "og-card.png"),
    );
    expect(png.readUInt32BE(16)).toBe(1200);
    expect(png.readUInt32BE(20)).toBe(630);
  });
});

// An ICO is a 6-byte header, then one 16-byte directory entry per image: width and height are
// the first two bytes of an entry, and 0 means 256. Google will not render a favicon smaller
// than 48x48 beside a search result, and nothing else in either gate looks inside this file.
const icoSizes = (): number[] => {
  const ico = readFileSync(
    join(import.meta.dirname, "../../public", "favicon.ico"),
  );
  return Array.from({ length: ico.readUInt16LE(4) }, (_unused, index) => {
    const entry = 6 + 16 * index;
    return ico.readUInt8(entry) || 256;
  });
};

describe("favicon.ico", () => {
  it("carries an entry Google will accept, which 16x16 alone is not", () => {
    expect(Math.max(...icoSizes())).toBeGreaterThanOrEqual(48);
  });

  it("keeps the small entries a browser tab picks from", () => {
    expect(icoSizes()).toContain(16);
    expect(icoSizes()).toContain(32);
  });
});

describe("index.html", () => {
  const index = readRoot("index.html");
  // Prettier reflows a long tag across lines, so the icon checks read a whitespace-collapsed
  // copy: what matters is which icons are declared, not where the line breaks fall.
  const collapsed = index.replaceAll(/\s+/g, " ");

  // SVG is not one of the formats Google Search accepts for a favicon, so the SVG declaration
  // alone leaves a result with a grey globe. These two are what Search actually reads.
  it("declares a raster icon large enough for search results", () => {
    expect(collapsed).toContain(
      '<link rel="icon" type="image/png" sizes="192x192" href="/favicon-192.png" />',
    );
    expect(collapsed).toContain('href="/favicon.ico"');
  });

  it("does not claim an icon size the file does not contain", () => {
    const declared = /<link[^>]*href="\/favicon\.ico"[^>]*sizes="([^"]+)"/.exec(
      collapsed,
    );
    expect(declared).not.toBeNull();
    const sizes = icoSizes();
    for (const size of declared![1]!.split(" ")) {
      expect(sizes).toContain(Number(size.split("x")[0]));
    }
  });

  it("declares a canonical URL", () => {
    expect(index).toContain(
      '<link rel="canonical" href="https://axonia.dev/" />',
    );
  });

  it("gives scrapers an absolute share image, since relative ones are not resolved", () => {
    expect(index).toContain('content="https://axonia.dev/og-card.png"');
    expect(index).toContain('content="1200"');
    expect(index).toContain('content="630"');
  });

  it("asks for the wide card rather than the small square one", () => {
    expect(index).toContain(
      'name="twitter:card" content="summary_large_image"',
    );
    expect(index).not.toContain('content="summary"');
  });

  it("carries structured data that parses and names the product", () => {
    const block =
      /<script type="application\/ld\+json">([\s\S]*?)<\/script>/.exec(index);
    expect(block).not.toBeNull();
    const graph = JSON.parse(block![1]!) as {
      "@graph": { "@type": string }[];
    };
    expect(graph["@graph"].map((node) => node["@type"])).toEqual([
      "Organization",
      "Person",
      "SoftwareApplication",
    ]);
  });

  // Four established entities are called Axonia, one of them a dictionary term. The founder's
  // real profiles are what tell Google this is a distinct entity from the other four, so they
  // are asserted rather than left to be inferred.
  it("disambiguates the brand with the founder's real profiles", () => {
    const block =
      /<script type="application\/ld\+json">([\s\S]*?)<\/script>/.exec(index);
    const graph = JSON.parse(block![1]!) as {
      "@graph": { "@type": string; sameAs?: string[] }[];
    };
    const person = graph["@graph"].find((node) => node["@type"] === "Person");

    expect(person?.sameAs).toEqual([
      "https://github.com/gdevxy",
      "https://www.linkedin.com/in/gabriel-dinant",
    ]);
  });

  it("keeps the empty root element the prerender injects into", () => {
    expect(index).toContain('<div id="root"></div>');
  });

  // The inline bootstrap and ThemeProvider must agree on the key, or a returning visitor's
  // saved theme is written by one and ignored by the other.
  it("bootstraps the theme from the same storage key the app writes", () => {
    expect(index).toContain(`"${STORAGE_KEY}"`);
  });
});

describe("app.html", () => {
  const app = readRoot("app.html");

  it("carries no canonical, because it is served at every client-routed path", () => {
    expect(app).not.toContain('rel="canonical"');
  });

  it("carries no Open Graph tags", () => {
    expect(app).not.toContain("og:");
  });
});
