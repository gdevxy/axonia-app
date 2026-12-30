import { describe, expect, it } from "vitest";

import { LEGAL_PAGES } from "@/cloud/features/legal/domain/legal-pages";
import { PUBLIC_PAGES } from "@/cloud/public-pages";

describe("PUBLIC_PAGES", () => {
  it("leads with the landing page, which renders from its own shell and rewrites no head", () => {
    const landing = PUBLIC_PAGES[0];
    expect(landing?.path).toBe("/");
    expect(landing?.from).toBe("dist/index.html");
    expect(landing?.head).toBeNull();
  });

  it("carries every published legal document and no withheld one", () => {
    const legalPaths = PUBLIC_PAGES.filter((page) =>
      page.path.startsWith("/legal/"),
    ).map((page) => page.path);

    expect(legalPaths).toEqual(
      LEGAL_PAGES.filter((page) => page.published).map(
        (page) => `/legal/${page.slug}`,
      ),
    );
  });

  it("gives every page other than the landing page a head to inject", () => {
    for (const page of PUBLIC_PAGES.slice(1)) {
      expect(page.head).not.toBeNull();
      expect(page.head?.canonical).toBe(`https://axonia.dev${page.path}`);
    }
  });

  it("gives every page a distinct output path and a content assertion", () => {
    const outputs = PUBLIC_PAGES.map((page) => page.out);
    expect(new Set(outputs).size).toBe(outputs.length);
    for (const page of PUBLIC_PAGES) {
      expect(page.mustContain.length).toBeGreaterThan(0);
    }
  });
});
