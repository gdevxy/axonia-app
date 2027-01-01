import { useEffect } from "react";
import {
  Navigate,
  type RouteObject,
  useParams,
  useSearchParams,
} from "react-router-dom";

import { useAuth } from "@/auth/session";
import { usePublicAccessToken } from "@/cloud/auth/use-public-access-token";
import { HubPreviewPage } from "@/cloud/features/hubs/ui/HubPreviewPage";
import { InvitePage } from "@/cloud/features/hubs/ui/InvitePage";
import { LegalPage } from "@/cloud/features/legal/ui/LegalPage";
import { useAuthMarketingActions } from "@/cloud/features/marketing/auth-marketing-actions";
import { MarketingActionsProvider } from "@/cloud/features/marketing/marketing-actions";
import { LandingPage } from "@/cloud/features/marketing/ui/LandingPage";
import { SsoTestCompletePage } from "@/cloud/features/sso/ui/SsoTestCompletePage";
import { CloudRootRedirect } from "@/cloud/organization-gates";
import { liftCurtain } from "@/components/patterns/ceremony/curtain";

function HubPreviewRoute() {
  const { address = "" } = useParams();
  usePublicAccessToken();
  return <HubPreviewPage address={address} />;
}

function LegalRoute() {
  const { slug = "" } = useParams();
  return <LegalPage slug={slug} />;
}

function InviteRoute() {
  const { code = "" } = useParams();
  const [searchParams] = useSearchParams();
  usePublicAccessToken();
  return (
    <InvitePage
      code={code}
      community={searchParams.get("community") ?? undefined}
    />
  );
}

// The front door is public only to a visitor with no session.
function LandingRoute() {
  const auth = useAuth();
  const marketingActions = useAuthMarketingActions();
  usePublicAccessToken();
  const anonymous = !auth.isLoading && !auth.isAuthenticated;
  useEffect(() => {
    if (anonymous) liftCurtain();
  }, [anonymous]);
  if (auth.isLoading) return null;
  if (!auth.isAuthenticated) {
    return (
      <MarketingActionsProvider actions={marketingActions}>
        <LandingPage />
      </MarketingActionsProvider>
    );
  }
  return <CloudRootRedirect />;
}

export const cloudPublicRoutes: RouteObject[] = [
  // The shareable hub funnel: renders for anonymous visitors.
  { path: "/c/:address", element: <HubPreviewRoute /> },
  // The invite landing: a valid code reveals even a private community's card.
  { path: "/invite/:code", element: <InviteRoute /> },
  // The marketing front door.
  { path: "/", element: <LandingRoute /> },
  // Former pages, whose links still lead somewhere true. The edge answers them first; this is for
  // a tab that was already open.
  { path: "/pricing", element: <Navigate to="/" replace /> },
  { path: "/legal/refunds", element: <Navigate to="/legal/terms" replace /> },
  // The legal documents: readable without an account, by design.
  { path: "/legal/:slug", element: <LegalRoute /> },
  // Where a brokered sign-in test ends. The browser that ran it was signed out again on the
  // way here, and whoever ran it may hold no axonia account, so a guard would answer a
  // finished test with a login prompt.
  { path: "/sso-test-complete", element: <SsoTestCompletePage /> },
];
