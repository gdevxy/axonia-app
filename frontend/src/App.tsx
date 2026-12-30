import { QueryClientProvider } from "@tanstack/react-query";
import { type ReactNode, useState } from "react";
import { RouterProvider } from "react-aria-components";
import {
  unstable_HistoryRouter as HistoryRouter,
  useHref,
  useNavigate,
  useRoutes,
} from "react-router-dom";

import { AppAuthProvider } from "@/auth/AppAuthProvider";
import { NerveStage } from "@/components/nerve/NerveStage";
import { createMorphHistory } from "@/components/patterns/morph/morph-history";
import { NoticeFrame } from "@/components/ui/NoticeLine";
import type { Edition } from "@/edition";
import { EditionProvider } from "@/edition-context";
import { UnsubscribePage } from "@/features/communication/ui/UnsubscribePage";
import { queryClient } from "@/lib/query-client";
import { AuthenticatedRoutes } from "@/routes/app-routes";
import { TelemetryView } from "@/telemetry/TelemetryView";
import { ThemeProvider } from "@/theme/ThemeProvider";

export default function App({ edition }: Readonly<{ edition: Edition }>) {
  const [history] = useState(createMorphHistory);
  return (
    <EditionProvider edition={edition}>
      <AppAuthProvider sessionlessPaths={edition.sessionlessPaths}>
        <QueryClientProvider client={queryClient}>
          <ThemeProvider>
            <NerveStage>
              <HistoryRouter history={history}>
                <TelemetryView />
                <AriaRouterProvider>
                  <NoticeFrame>
                    <EditionRoutes edition={edition} />
                  </NoticeFrame>
                </AriaRouterProvider>
              </HistoryRouter>
            </NerveStage>
          </ThemeProvider>
        </QueryClientProvider>
      </AppAuthProvider>
    </EditionProvider>
  );
}

function EditionRoutes({ edition }: Readonly<{ edition: Edition }>) {
  return useRoutes([
    ...edition.publicRoutes,
    // Public in every edition: the mail-footer unsubscribe link. Holding the token is what
    // authorizes it, never a session, so it sits outside AuthGuard entirely.
    { path: "/unsubscribe", element: <UnsubscribePage /> },
    // Everything else requires a session.
    {
      path: "*",
      element: <AuthenticatedRoutes routes={edition.authenticatedRoutes} />,
    },
  ]);
}

const ABSOLUTE_HREF = /^[a-z][a-z\d+.-]*:/i;

// react-aria's own links (react-aria-components' `href` items, e.g. AccountMenu's
// Account settings / Organization settings / Documentation) default to a native `isNative: true`
// router - a real anchor click, full document navigation - unless a `RouterProvider` is in scope.
// This is the one place that needs to exist: every current and future react-aria link in the app
// gets client-side navigation from it, rather than each caller having to know to opt in.
// Trap: the router's `useHref` resolves an absolute or `mailto:` href as a path relative to the
// current location, so a link to another site keeps its own address instead.
function useLinkHref(href: string): string {
  const routed = useHref(href);
  return ABSOLUTE_HREF.test(href) ? href : routed;
}

function AriaRouterProvider({ children }: Readonly<{ children: ReactNode }>) {
  const navigate = useNavigate();
  return (
    <RouterProvider
      navigate={(path, options) => void navigate(path, options)}
      useHref={useLinkHref}
    >
      {children}
    </RouterProvider>
  );
}
