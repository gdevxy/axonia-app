import { LEGAL_PAGES } from "@/cloud/features/legal/domain/legal-pages";

/** The head a prerendered page injects into the app shell. Null for the landing page, which has its own. */
interface PublicPageHead {
  readonly title: string;
  readonly description: string;
  readonly canonical: string;
}

/**
 * One page offered to the public: linked, listed for search engines, left indexable at the edge, and
 * prerendered so a crawler that runs no JavaScript receives the real text.
 *
 * This is the single list those four things are derived from. Before it, the legal documents were driven by
 * LEGAL_PAGES.published while the landing page was hardcoded separately into the sitemap, the prerender script
 * and the Worker - so the principle docs/product/legal states, that nothing is advertised in one place and
 * withheld in another, only held inside the legal context.
 *
 * The Worker is the one consumer that cannot import this: edge/ bundles independently and has no access to
 * frontend TypeScript at runtime. Its INDEXABLE_PATHS therefore stays a literal, held in agreement by
 * edge/src/legal-pages.test.ts, which reads this file from disk.
 */
export interface PublicPage {
  /** The path as it is served, and as it appears in the sitemap and on the edge's allowlist. */
  readonly path: string;
  /** Where the prerender script writes the finished HTML. */
  readonly out: string;
  /** The built shell this page's markup is injected into. */
  readonly from: "dist/index.html" | "dist/app.html";
  /** The one string whose absence means this page stopped working. The build refuses to ship without it. */
  readonly mustContain: string;
  readonly head: PublicPageHead | null;
}

const legalPage = (
  slug: string,
  title: string,
  description: string,
  mustContain: string,
): PublicPage => ({
  path: `/legal/${slug}`,
  out: `dist/legal/${slug}.html`,
  from: "dist/app.html",
  mustContain,
  head: {
    title: `${title} · axonia`,
    description,
    canonical: `https://axonia.dev/legal/${slug}`,
  },
});

/**
 * What each published legal document asserts rendered. Keyed by slug so a document can name the
 * one string that proves it rendered correctly; one with no entry here falls back to asserting its
 * own title instead, a weaker but still non-empty assertion, rather than shipping unchecked.
 */
const LEGAL_ASSERTIONS: Readonly<Record<string, string>> = {
  privacy: "which is why there is no cookie banner",
  terms: "Terms of use",
  security: "No security certification",
};

export const PUBLIC_PAGES: readonly PublicPage[] = [
  {
    path: "/",
    out: "dist/index.html",
    from: "dist/index.html",
    mustContain: "What a guild learns stays alive",
    head: null,
  },
  ...LEGAL_PAGES.filter((page) => page.published).map((page) =>
    legalPage(
      page.slug,
      page.title,
      page.description,
      LEGAL_ASSERTIONS[page.slug] ?? page.title,
    ),
  ),
];
