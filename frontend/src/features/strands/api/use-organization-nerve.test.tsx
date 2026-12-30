import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { UNBORN } from "@/components/nerve/nerve-data";
import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import { useOrganizationPlace } from "@/features/strands/api/use-organization-nerve";
import { stubFetchJson } from "@/test/fetch";
import { inQueryClient } from "@/test/query-client";

function inStore() {
  const store = new NerveStore();
  const { wrapper: Client } = inQueryClient();
  const wrapper = ({ children }: Readonly<{ children: ReactNode }>) => (
    <Client>
      <NerveContext value={store}>{children}</NerveContext>
    </Client>
  );
  return { store, wrapper };
}

describe("the calm band of the organization's pages", () => {
  afterEach(() => vi.restoreAllMocks());

  it("shows the ring while no community has met", async () => {
    // given
    stubFetchJson([]);
    const { store, wrapper } = inStore();

    // when
    renderHook(() => useOrganizationPlace(), { wrapper });

    // then
    expect(store.scene()).toBeNull();
    await waitFor(() =>
      expect(store.scene()).toEqual({
        data: UNBORN,
        view: { kind: "hint" },
        highlight: null,
      }),
    );
  });

  it("falls back to the ring when the rhythm cannot be read", async () => {
    // given
    vi.spyOn(globalThis, "fetch").mockRejectedValue(new Error("offline"));
    const { store, wrapper } = inStore();

    // when
    renderHook(() => useOrganizationPlace(), { wrapper });

    // then
    await waitFor(() => expect(store.scene()?.data).toBe(UNBORN));
  });
});
