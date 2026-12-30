import { renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMemories } from "@/features/events/api/use-memories";
import { useUpcomingSessions } from "@/features/events/api/use-sessions";
import type { Memory } from "@/features/events/domain/memory";
import type { Session } from "@/features/events/domain/session";
import { useOpenWork } from "@/features/health/api/use-open-work";
import { aScheduledSession } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-memories", () => ({ useMemories: vi.fn() }));
vi.mock("@/features/events/api/use-sessions", () => ({
  useUpcomingSessions: vi.fn(),
}));

const AT = "2026-10-28T17:00:00Z";
const A_TALK = { presenterUserIds: ["alice"] };
const A_FREE_PLACE = { presenterUserIds: [] };

function sectionsWith(slots: readonly object[]): Session["sections"] {
  return [{ slots }] as unknown as Session["sections"];
}

function memory(
  sessionId: number | null,
  {
    status = "HELD",
    artifacts = 0,
    slots = [A_TALK],
  }: { status?: string; artifacts?: number; slots?: object[] } = {},
): Memory {
  return {
    entry: {
      sessionId,
      scheduledAt: AT,
      status,
      sections: sectionsWith(slots),
    },
    traces: { loves: 0, recorded: false, artifacts },
  } as unknown as Memory;
}

function answer(sessions: Session[], memories: Memory[]) {
  vi.mocked(useUpcomingSessions).mockReturnValue({
    data: { content: sessions },
  } as never);
  vi.mocked(useMemories).mockReturnValue({
    data: { pages: [{ items: memories, next: null }] },
  } as never);
}

const openWork = () => renderHook(() => useOpenWork("ring")).result.current;

beforeEach(() => vi.clearAllMocks());

describe("useOpenWork", () => {
  it("counts the free places of the next session", () => {
    // given
    const session = aScheduledSession({
      id: 7,
      scheduledAt: AT,
      sections: sectionsWith([A_TALK, A_FREE_PLACE, A_FREE_PLACE]),
    });
    answer([session], []);

    // when
    const work = openWork();

    // then
    expect(work?.upcoming).toEqual({ id: 7, at: AT, freePlaces: 2 });
  });

  it("lists the past sessions nobody closed", () => {
    // given
    answer([], [memory(5, { status: "SCHEDULED" }), memory(4)]);

    // when
    const work = openWork();

    // then
    expect(work?.unclosed).toEqual([{ id: 5, at: AT }]);
  });

  it("lists only held sessions with talks that left nothing in the Library", () => {
    // given
    answer(
      [],
      [
        memory(5),
        memory(4, { artifacts: 2 }),
        memory(3, { slots: [] }),
        memory(2, { status: "SKIPPED" }),
        memory(1, { slots: [A_FREE_PLACE] }),
        memory(null),
      ],
    );

    // when
    const work = openWork();

    // then
    expect(work?.withoutResources).toEqual([{ id: 5, at: AT }]);
  });

  it("knows nothing until both reads have answered", () => {
    // given
    answer([], []);
    vi.mocked(useMemories).mockReturnValue({ data: undefined } as never);

    // when
    const work = openWork();

    // then
    expect(work).toBeUndefined();
  });
});
