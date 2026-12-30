import { MDXProvider } from "@mdx-js/react";
import type { ComponentType } from "react";

import { Wordmark } from "@/cloud/components/ui/Wordmark";
import { mdxComponents } from "@/components/mdx/mdx-components";
import { NotFoundScreen } from "@/components/patterns/NotFoundPage";

import { findLegalPage } from "../domain/legal-pages";

/**
 * The only way back to axonia from a legal document. These pages render outside the app
 * shell and are often the first page somebody lands on from a search engine, so without
 * this there is no route home by any means and no history to go back through.
 *
 * Deliberately bare: no sign-in, no call to action. A legal document should read as sober
 * rather than marketed, and this is a way out, not a pitch.
 *
 * The link home is the Wordmark's own, so every surface that signs a page carries the same
 * one. Wrapping it again here would nest anchors.
 */
function LegalHeader() {
  return (
    <header className="border-border border-b">
      <div className="mx-auto flex max-w-3xl px-6 py-4">
        <Wordmark size="sm" />
      </div>
    </header>
  );
}

function LegalDocument({ Component }: Readonly<{ Component: ComponentType }>) {
  return (
    <article className="doc-prose mx-auto px-6 py-16">
      <MDXProvider components={mdxComponents}>
        <Component />
      </MDXProvider>
    </article>
  );
}

/**
 * A legal document, rendered on its own rather than inside the app shell: these pages are read by
 * people who are not signed in, and often by people deciding whether to sign in at all.
 *
 * An unrecognised slug gets the same not-found page as any other unmatched route rather than a
 * blank document, because `/legal/anything` is exactly the URL a stale link or a typo produces.
 */
export function LegalPage({ slug }: Readonly<{ slug: string }>) {
  const page = findLegalPage(slug);
  if (page === undefined) return <NotFoundScreen />;
  return (
    <>
      <LegalHeader />
      <LegalDocument Component={page.Component} />
    </>
  );
}
