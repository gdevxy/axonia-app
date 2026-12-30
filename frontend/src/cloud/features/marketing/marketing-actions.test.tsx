import { renderHook } from "@testing-library/react";
import type { ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";

import {
  MarketingActionsProvider,
  useMarketingActions,
} from "./marketing-actions";

describe("useMarketingActions", () => {
  it("hands the page the actions the app supplied", () => {
    const actions = { startFree: vi.fn(), signIn: vi.fn() };
    const wrapper = ({ children }: { children: ReactNode }) => (
      <MarketingActionsProvider actions={actions}>
        {children}
      </MarketingActionsProvider>
    );

    const { result } = renderHook(() => useMarketingActions(), { wrapper });

    expect(result.current).toBe(actions);
  });

  it("refuses to render outside a provider rather than silently doing nothing", () => {
    expect(() => renderHook(() => useMarketingActions())).toThrow(
      /MarketingActionsProvider/,
    );
  });
});
