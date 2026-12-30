import { renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useGuildPeople } from "@/features/community/api/use-guild-people";
import { useEveryMember } from "@/features/community/api/use-membership";
import { useMapContributions } from "@/features/expertise/api/use-map-contributions";
import { useOpenDoors } from "@/features/expertise/api/use-open-doors";
import { useUsers } from "@/features/identity/api/use-users";
import { useStrands } from "@/features/strands/api/use-strands";

vi.mock("@/features/community/api/use-membership", () => ({
  useEveryMember: vi.fn(),
}));
vi.mock("@/features/expertise/api/use-map-contributions", () => ({
  useMapContributions: vi.fn(),
}));
vi.mock("@/features/expertise/api/use-open-doors", () => ({
  useOpenDoors: vi.fn(),
}));
vi.mock("@/features/identity/api/use-users", () => ({ useUsers: vi.fn() }));
vi.mock("@/features/strands/api/use-strands", () => ({ useStrands: vi.fn() }));

const NOTHING = { data: undefined } as never;
const ROSTER = {
  data: { content: [{ userId: "ada", role: "MEMBER", joinedAt: "x" }] },
} as never;
const NAMES = { data: { ada: { displayName: "Ada Moreau" } } } as never;

const people = () =>
  renderHook(() => useGuildPeople("ring")).result.current.people;

beforeEach(() => {
  vi.mocked(useEveryMember).mockReturnValue(ROSTER);
  vi.mocked(useUsers).mockReturnValue(NAMES);
  vi.mocked(useStrands).mockReturnValue(NOTHING);
  vi.mocked(useMapContributions).mockReturnValue(NOTHING);
  vi.mocked(useOpenDoors).mockReturnValue(NOTHING);
});

describe("useGuildPeople", () => {
  it("waits for the names, so nobody flashes by as a deleted member", () => {
    // given
    vi.mocked(useUsers).mockReturnValue(NOTHING);

    // when
    const found = people();

    // then
    expect(found).toBeUndefined();
  });

  it("stands without what is known about each person", () => {
    // when
    const found = people();

    // then
    expect(found).toEqual([
      expect.objectContaining({ name: "Ada Moreau", subjects: [], openOn: [] }),
    ]);
  });

  it("is empty for a community nobody joined", () => {
    // given
    vi.mocked(useEveryMember).mockReturnValue({
      data: { content: [] },
    } as never);
    vi.mocked(useUsers).mockReturnValue(NOTHING);

    // when
    const found = people();

    // then
    expect(found).toEqual([]);
  });
});
