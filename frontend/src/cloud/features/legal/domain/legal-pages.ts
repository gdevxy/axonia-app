import type { ComponentType } from "react";

import Imprint from "../content/imprint.mdx";
import Privacy from "../content/privacy.mdx";
import Security from "../content/security.mdx";
import Terms from "../content/terms.mdx";
import { EFFECTIVE_DATES } from "./effective-dates";

interface LegalPage {
  readonly slug: string;
  readonly title: string;
  readonly description: string;
  /**
   * Whether this document is advertised on the public surface: linked from the marketing footer,
   * listed in the sitemap, left indexable at the edge, and prerendered. An unpublished page still
   * renders through `/legal/:slug` for anyone who types the URL - the content is written and kept
   * working, it is simply not offered to anyone.
   */
  readonly published: boolean;
  /** ISO date the current text of this document took effect, printed on it once it is published. */
  readonly effectiveDate: string;
  readonly Component: ComponentType;
}

export const LEGAL_PAGES: readonly LegalPage[] = [
  {
    slug: "privacy",
    title: "Privacy notice",
    description:
      "What axonia holds about you, why, who else touches it, and what you can do about it.",
    published: true,
    effectiveDate: EFFECTIVE_DATES.privacy,
    Component: Privacy,
  },
  {
    slug: "terms",
    title: "Terms of use",
    description: "The terms you agree to when you use axonia.",
    published: true,
    effectiveDate: EFFECTIVE_DATES.terms,
    Component: Terms,
  },
  {
    slug: "security",
    title: "Security",
    description:
      "How axonia protects the data it holds, and where it falls short.",
    published: true,
    effectiveDate: EFFECTIVE_DATES.security,
    Component: Security,
  },
  // The imprint is written but withheld. CONTROLLER.address still carries the literal
  // FILL IN BEFORE PUBLISHING placeholder, because a legal address cannot be invented, and a
  // document that names it is worse than no document: the whole point of these pages is that a
  // stranger can verify something. It is kept here, rather than deleted, so that publishing it is
  // a short checklist rather than rewriting the work.
  //
  // To publish it, in this order:
  //   1. frontend/src/cloud/features/legal/domain/controller.ts - supply the real address, which is what
  //      removes the placeholder. Nothing below is safe until this is done.
  //   2. frontend/src/cloud/features/legal/content/imprint.mdx - add the Effective line under the title,
  //      as the other documents print it (`<p>Effective {effectiveDateOf("imprint")}.</p>`, with
  //      its import), and set EFFECTIVE_DATES.imprint in effective-dates.ts to the publish day.
  //      Until then the imprint's date is data that nothing prints.
  //   3. this file - flip `published` to true on the entry below.
  //   4. frontend/public/sitemap.xml - add <loc>https://axonia.dev/legal/imprint</loc>.
  //      frontend/src/cloud/public-assets.test.ts derives the expected list from `published`, so it
  //      starts demanding that entry the moment step 3 lands.
  //   5. frontend/src/cloud/features/marketing/ui/MarketingFooter.tsx - restore the "Legal notice" link,
  //      and update MarketingFooter.test.tsx, which currently asserts the link is absent.
  //   6. edge/src/index.ts - add "/legal/imprint" to INDEXABLE_PATHS, and move it in
  //      edge/src/index.test.ts from the noindex case to the indexable one.
  //   7. edge/src/legal-pages.test.ts - add "imprint" back to the slug list. The prerender
  //      script needs no change: it iterates PUBLIC_PAGES, so flipping `published` above is
  //      what makes it prerender the imprint too.
  {
    slug: "imprint",
    title: "Legal notice",
    description: "Who operates axonia, and how to reach them.",
    published: false,
    effectiveDate: EFFECTIVE_DATES.imprint,
    Component: Imprint,
  },
];

export function findLegalPage(slug: string): LegalPage | undefined {
  return LEGAL_PAGES.find((page) => page.slug === slug);
}
