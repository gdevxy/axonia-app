import { renderToStaticMarkup } from "react-dom/server";

import { LegalPage } from "@/cloud/features/legal/ui/LegalPage";
import { MarketingActionsProvider } from "@/cloud/features/marketing/marketing-actions";
import { LandingPage } from "@/cloud/features/marketing/ui/LandingPage";
import { OgCard } from "@/cloud/features/marketing/ui/OgCard";
import { PUBLIC_PAGES } from "@/cloud/public-pages";
import { ThemeProvider } from "@/theme/ThemeProvider";

// Re-exported so scripts/prerender.mjs reaches the declaration through the same built module it already
// imports the render functions from. The script is plain Node and cannot resolve TypeScript or the @/ alias.
export { PUBLIC_PAGES };

// The CTAs are inert here. They need an OIDC client that only exists in a browser, and this
// markup is replaced by the live tree the moment the bundle mounts: App.tsx still renders the
// same LandingPage, and still redirects an authenticated visitor into the app instead.
const inert = { startFree: () => {}, signIn: () => {} };

/**
 * The landing page as static markup, injected into dist/index.html at build time so the first
 * byte of https://axonia.dev carries the pitch. renderToStaticMarkup rather than
 * renderToString: the client mounts with createRoot, not hydrateRoot, so there is no hydration
 * contract to honour and no reason to emit hydration markers.
 */
export function renderLandingHtml(): string {
  return renderToStaticMarkup(
    <ThemeProvider>
      <MarketingActionsProvider actions={inert}>
        <LandingPage />
      </MarketingActionsProvider>
    </ThemeProvider>,
  );
}

/** The share card as static markup, for `scripts/og-card.mjs` to screenshot. */
export function renderOgCardHtml(): string {
  return renderToStaticMarkup(
    <ThemeProvider>
      <OgCard />
    </ThemeProvider>,
  );
}

/**
 * One public page as static markup, chosen by the path the declaration names. A dispatcher rather than one
 * exported function per page: scripts/prerender.mjs iterates PUBLIC_PAGES and cannot look up a function by name.
 */
export function renderPublicHtml(path: string): string {
  if (path === "/") {
    return renderLandingHtml();
  }
  if (path.startsWith("/legal/")) {
    return renderToStaticMarkup(
      <ThemeProvider>
        <LegalPage slug={path.slice("/legal/".length)} />
      </ThemeProvider>,
    );
  }
  throw new Error(`No renderer for public page ${path}`);
}
