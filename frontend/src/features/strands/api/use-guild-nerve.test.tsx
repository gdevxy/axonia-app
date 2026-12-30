import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { UNBORN } from "@/components/nerve/nerve-data";
import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import {
  useGuildNerve,
  useGuildPlace,
} from "@/features/strands/api/use-guild-nerve";
import { useOrganizationRhythm } from "@/features/strands/api/use-strands";
import { stubFetchJson } from "@/test/fetch";
import { inQueryClient } from "@/test/query-client";

const WHOLE = { kind: "whole" as const };
const GUILD = {
  named: true,
  strands: [{ key: "area:1", name: "Testing", talks: 1, lastAt: null }],
  sessions: [
    {
      id: 1,
      title: "First",
      at: "2026-11-01T09:00:00Z",
      state: "HELD",
      talks: [{ strand: 0, count: 1 }],
    },
  ],
};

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

describe("a guild's nerve", () => {
  afterEach(() => vi.restoreAllMocks());

  it("shows the view a page asks for, once the strands are here", async () => {
    // given
    stubFetchJson(GUILD);
    const { store, wrapper } = inStore();

    // when
    renderHook(() => useGuildNerve("guild", WHOLE, 0), { wrapper });

    // then
    expect(store.scene()).toBeNull();
    await waitFor(() =>
      expect(store.scene()).toMatchObject({
        data: { strands: ["Testing"], columns: [[1]] },
        view: WHOLE,
        highlight: 0,
      }),
    );
  });

  it.each([
    ["never met", { ...GUILD, sessions: [] }, 200],
    ["could not be read", {}, 404],
  ])("shows the ring for a guild that %s", async (_, answer, status) => {
    // given
    stubFetchJson(answer, status);
    const { store, wrapper } = inStore();

    // when
    renderHook(() => useGuildNerve("guild", WHOLE), { wrapper });

    // then
    await waitFor(() =>
      expect(store.scene()).toEqual({
        data: UNBORN,
        view: { kind: "ring" },
        highlight: null,
      }),
    );
  });

  it("lies as a calm band over every page of the guild", async () => {
    // given
    stubFetchJson(GUILD);
    const { store, wrapper } = inStore();

    // when
    renderHook(() => useGuildPlace("guild"), { wrapper });

    // then
    await waitFor(() => expect(store.scene()?.view).toEqual({ kind: "hint" }));
  });

  it("asks for nothing where no guild is named", () => {
    // given
    const fetchSpy = stubFetchJson(GUILD);
    const { store, wrapper } = inStore();

    // when
    renderHook(() => useGuildPlace(""), { wrapper });

    // then
    expect(fetchSpy).not.toHaveBeenCalled();
    expect(store.scene()).toBeNull();
  });
});

describe("useOrganizationRhythm", () => {
  afterEach(() => vi.restoreAllMocks());

  it("reads every community's months", async () => {
    // given
    stubFetchJson([]);
    const { wrapper } = inStore();

    // when
    const { result } = renderHook(() => useOrganizationRhythm(), { wrapper });

    // then
    await waitFor(() => expect(result.current.data).toEqual([]));
  });
});
