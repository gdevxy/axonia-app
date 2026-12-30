import { useMemo } from "react";

import { useAuth } from "@/auth/session";

import type { MarketingActions } from "./marketing-actions";
import { START_PATH } from "./marketing-links";

/**
 * The app-side adapter for the marketing slice's actions port. Both CTAs open the
 * OIDC sign-in; `startFree` hints a post-login return to the Discover lobby, where
 * the self-serve hub-creation funnel lives.
 */
export function useAuthMarketingActions(): MarketingActions {
  const auth = useAuth();
  return useMemo(
    () => ({
      startFree: () =>
        void auth.signinRedirect({ state: { returnTo: START_PATH } }),
      signIn: () => void auth.signinRedirect(),
    }),
    [auth],
  );
}
