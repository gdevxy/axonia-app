import { createContext, type ReactNode, useContext } from "react";

/**
 * The two auth-driven actions the landing page offers. The marketing slice declares
 * them and never learns how they are performed, which is what lets the page render
 * in Node at build time: an OIDC client only exists in a browser.
 */
export interface MarketingActions {
  startFree: () => void;
  signIn: () => void;
}

const MarketingActionsContext = createContext<MarketingActions | null>(null);

export function MarketingActionsProvider({
  actions,
  children,
}: Readonly<{ actions: MarketingActions; children: ReactNode }>) {
  return (
    <MarketingActionsContext value={actions}>
      {children}
    </MarketingActionsContext>
  );
}

export function useMarketingActions(): MarketingActions {
  const actions = useContext(MarketingActionsContext);
  if (actions === null) {
    throw new Error(
      "useMarketingActions must be used within a MarketingActionsProvider",
    );
  }
  return actions;
}
