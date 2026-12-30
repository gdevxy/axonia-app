import { QueryClient } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { expertiseKeys } from "@/features/expertise/api/query-keys";
import { useNamedAreaActions } from "@/features/expertise/api/use-named-areas";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: {
    placeInNamedArea: vi.fn(),
    removeFromNamedArea: vi.fn(),
  },
}));

const gateway = vi.mocked(httpExpertiseGateway);
const KEY = expertiseKeys.namedAreas("guild");
const STREAMING = { id: 7, name: "Streaming", tags: ["kafka", "flink"] };
const STORAGE = { id: 8, name: "Storage", tags: ["postgres"] };

let client: QueryClient;

const actions = () =>
  renderHook(() => useNamedAreaActions("guild"), inQueryClient(client)).result
    .current;

const tagsShown = () =>
  client
    .getQueryData<(typeof STREAMING)[]>(KEY)
    ?.map((area) => area.tags.join(" "));

beforeEach(() => {
  vi.clearAllMocks();
  client = new QueryClient();
  client.setQueryData(KEY, [STREAMING, STORAGE]);
  gateway.placeInNamedArea.mockReturnValue(new Promise(() => {}));
  gateway.removeFromNamedArea.mockReturnValue(new Promise(() => {}));
});

it("shows a tag where it was put before the server answers", async () => {
  // when
  actions().placeInNamedArea(8, "kafka");

  // then
  await waitFor(() => expect(tagsShown()).toEqual(["flink", "postgres kafka"]));
});

it("shows a tag out of its subject before the server answers", async () => {
  // when
  actions().removeFromNamedArea("kafka");

  // then
  await waitFor(() => expect(tagsShown()).toEqual(["flink", "postgres"]));
});

it("reads the list again only once the last of several tags is there", async () => {
  // given
  const invalidate = vi.spyOn(client, "invalidateQueries");
  const arrived: (() => void)[] = [];
  gateway.placeInNamedArea.mockImplementation(
    () => new Promise((resolve) => arrived.push(() => resolve(undefined))),
  );
  const { placeInNamedArea } = actions();
  placeInNamedArea(8, "kafka");
  placeInNamedArea(8, "flink");
  await waitFor(() => expect(arrived).toHaveLength(2));

  // when
  arrived[0]?.();
  await Promise.resolve();

  // then
  expect(invalidate).not.toHaveBeenCalled();

  // when
  arrived[1]?.();

  // then
  await waitFor(() =>
    expect(invalidate).toHaveBeenCalledWith({ queryKey: KEY }),
  );
});
