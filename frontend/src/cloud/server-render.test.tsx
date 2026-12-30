import { renderToStaticMarkup } from "react-dom/server";
import { afterEach, describe, expect, it, vi } from "vitest";

import { MarketingActionsProvider } from "@/cloud/features/marketing/marketing-actions";
import { LandingPage } from "@/cloud/features/marketing/ui/LandingPage";
import { ThemeProvider } from "@/theme/ThemeProvider";

// The build prerenders this exact tree in Node, where there is no window and no
// IntersectionObserver. jsdom supplies both, so a test that does not stub them away would
// pass while the build failed. Stubbing turns "the deploy breaks" into "a unit test fails".
const renderOnServer = (): string => {
  vi.stubGlobal("window", undefined);
  vi.stubGlobal("IntersectionObserver", undefined);
  return renderToStaticMarkup(
    <ThemeProvider>
      <MarketingActionsProvider
        actions={{ startFree: () => {}, signIn: () => {} }}
      >
        <LandingPage />
      </MarketingActionsProvider>
    </ThemeProvider>,
  );
};

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("the landing page rendered on a server", () => {
  it("renders at all", () => {
    expect(() => renderOnServer()).not.toThrow();
  });

  it("carries the headline in the markup", () => {
    expect(renderOnServer()).toContain("What a guild learns stays alive");
  });

  it("carries the pitch, not just the headline", () => {
    expect(renderOnServer()).toContain(
      "keeps what was said and ties it to everything",
    );
  });

  it("emits the whole page rather than a headline and an empty shell", () => {
    const markup = renderOnServer();
    expect(markup).toContain("Every subject keeps its thread");
    expect(markup).toContain("Assistants are members too");
  });

  it("does not ship its content hidden behind a picture that is not there", () => {
    expect(renderOnServer()).not.toContain('data-on="false"');
  });
});
