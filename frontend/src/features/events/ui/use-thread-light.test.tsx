import { act, renderHook, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import type { Session } from "@/features/events/domain/session";
import { useThreadLight } from "@/features/events/ui/use-thread-light";
import { stubFetchRoutes } from "@/test/fetch-routes";
import { homeRoutes, NEXT, PAST } from "@/test/guild-home-view";
import { inQueryClient } from "@/test/query-client";
import { aSection, aSlot } from "@/test/session-fixture";

const withTalks = (tags: string[][]): Session => ({
  ...NEXT,
  sections: [
    aSection({
      id: 5,
      slots: tags.map((of, i) => aSlot({ id: 21 + i, tags: of })),
    }),
  ],
});

/** A guild of three subjects whose session on show has talks on all of them. */
function threeStrands(start: Session): Record<string, unknown> {
  const strand = (key: string, name: string) => ({
    key,
    name,
    talks: 1,
    lastAt: null,
  });
  return {
    ...homeRoutes([PAST, start]),
    "/axonia/communities/guild/strands": {
      named: false,
      strands: [
        strand("tag:react", "react"),
        strand("tag:vue", "vue"),
        strand("rest", "Everything else"),
      ],
      sessions: [
        {
          id: start.id,
          title: null,
          at: start.scheduledAt,
          state: "PLANNED",
          talks: [0, 1, 2].map((at) => ({ strand: at, count: 1 })),
        },
      ],
      matching: { subjects: [["react"], ["vue"]], aliases: {} },
    },
  };
}

async function lit(
  way: "travel" | "flash",
  start: Session,
  routes = homeRoutes([PAST, start]),
) {
  stubFetchRoutes(routes);
  const store = new NerveStore();
  const travel = vi.spyOn(store, "travel");
  const flash = vi.spyOn(store, "flash");
  const { wrapper: Client } = inQueryClient();
  const { result, rerender } = renderHook(
    ({ session }) => useThreadLight("guild", session, way),
    {
      initialProps: { session: start },
      wrapper: ({ children }) => (
        <Client>
          <NerveContext value={store}>{children}</NerveContext>
        </Client>
      ),
    },
  );
  await waitFor(() => expect(result.current.size).toBe(1));
  return { travel, flash, change: (session: Session) => rerender({ session }) };
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("useThreadLight", () => {
  it("stays dark while nothing joins the session", async () => {
    // when
    const { travel, flash, change } = await lit(
      "travel",
      withTalks([["react"]]),
    );
    change({ ...withTalks([["react"]]), notes: "Bring a laptop" });

    // then
    expect(travel).not.toHaveBeenCalled();
    expect(flash).not.toHaveBeenCalled();
  });

  it("runs along the strand of a talk that joins, and flashes where it lands", async () => {
    // given
    const { travel, flash, change } = await lit(
      "travel",
      withTalks([["react"]]),
    );

    // when
    change(withTalks([["react"], ["react"]]));

    // then
    expect(travel).toHaveBeenCalledWith(
      expect.objectContaining({ strand: 0, fromColumn: 0, toColumn: 1 }),
    );
    act(() => travel.mock.calls[0]?.[0].onArrival?.());
    expect(flash).toHaveBeenCalledWith(1, 0);
  });

  it("flashes in place on the page of the session itself", async () => {
    // given
    const { travel, flash, change } = await lit(
      "flash",
      withTalks([["react"]]),
    );

    // when
    change(withTalks([["react"], ["react"]]));

    // then
    expect(flash).toHaveBeenCalledWith(1, 0);
    expect(travel).not.toHaveBeenCalled();
  });

  it("flashes without a colour for a talk on no strand", async () => {
    // given
    const { travel, flash, change } = await lit(
      "travel",
      withTalks([["react"]]),
    );

    // when
    change(withTalks([["react"], []]));

    // then
    expect(flash).toHaveBeenCalledWith(1, null);
    expect(travel).not.toHaveBeenCalled();
  });

  it("flashes on the strand of the new talk when it settles the one of an older talk", async () => {
    // given
    const start = withTalks([["react"], []]);
    const { flash, change } = await lit("flash", start, threeStrands(start));

    // when
    change(withTalks([["react"], [], ["vue"]]));

    // then
    expect(flash).toHaveBeenCalledWith(0, 1);
  });
});
