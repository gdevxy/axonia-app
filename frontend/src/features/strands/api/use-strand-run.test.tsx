import { renderHook, waitFor } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";

import { useStrandRun } from "@/features/strands/api/use-strand-run";
import { stubFetchJson } from "@/test/fetch";
import { inQueryClient } from "@/test/query-client";

const session = (id: number, state = "HELD") => ({
  id,
  title: null,
  at: `2026-0${String(id)}-01T09:00:00Z`,
  state,
  talks: [],
});
const GUILD = {
  named: true,
  strands: [
    { key: "tag:react", name: "react", talks: 1, lastAt: null },
    { key: "area:3", name: "Events", talks: 1, lastAt: null },
  ],
  sessions: [session(1), session(2), session(3), session(4, "PLANNED")],
  matching: {
    subjects: [["react"], ["kafka", "postgres"]],
    aliases: { "apache-kafka": "kafka" },
  },
};
afterEach(() => vi.restoreAllMocks());

async function renderRun(guild = GUILD) {
  stubFetchJson(guild);
  const { wrapper } = inQueryClient();
  const { result } = renderHook(() => useStrandRun("guild"), { wrapper });
  await waitFor(() => expect(result.current(["kafka"], 2)).not.toBeNull());
  return result.current;
}

it("leads along the strand of the tags to the session they came from", async () => {
  // when
  const runTo = await renderRun();

  // then
  expect(runTo(["unknown", "kafka"], 2)).toEqual({
    strand: 1,
    name: "Events",
    fromColumn: 0,
    toColumn: 1,
  });
});

it("ends at the next session for what came from none", async () => {
  // when
  const runTo = await renderRun();

  // then
  expect(runTo(["react"], null)).toMatchObject({ strand: 0, toColumn: 3 });
});

it("leads nowhere for tags that belong to no subject", async () => {
  // when
  const runTo = await renderRun();

  // then
  expect(runTo(["unknown"], 2)).toBeNull();
});

it.each([
  ["most of the tags name", ["react", "kafka", "postgres"]],
  ["a merged spelling belongs to", ["apache-kafka"]],
])("leads along the subject %s", async (_, tags) => {
  // when
  const runTo = await renderRun();

  // then
  expect(runTo(tags, 2)).toMatchObject({ strand: 1 });
});

it("ends where the session is drawn once older ones are folded together", async () => {
  // given
  const sessions = Array.from({ length: 300 }, (_, index) => ({
    ...session(1),
    id: index + 1,
  }));

  // when
  const runTo = await renderRun({ ...GUILD, sessions });

  // then
  expect(runTo(["kafka"], 281)).toMatchObject({
    fromColumn: 131,
    toColumn: 140,
  });
});
