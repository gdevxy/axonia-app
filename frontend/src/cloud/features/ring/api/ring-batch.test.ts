import { describe, expect, it, vi } from "vitest";

import type { WornRing } from "../domain/ring";
import { batchedRingLookup } from "./ring-batch";

function server(worn: WornRing[]) {
  return vi.fn((ids: string[]) =>
    Promise.resolve(worn.filter((one) => ids.includes(one.subject))),
  );
}

describe("batchedRingLookup", () => {
  it("asks once, sorted and deduplicated, for every subject asked in the same turn", async () => {
    const resolveRings = server([{ subject: "bob", ring: "TEAL" }]);
    const lookup = batchedRingLookup(resolveRings);

    const rings = await Promise.all([
      lookup("carol"),
      lookup("bob"),
      lookup("carol"),
    ]);

    expect(resolveRings).toHaveBeenCalledOnce();
    expect(resolveRings).toHaveBeenCalledWith(["bob", "carol"]);
    expect(rings).toEqual([null, "TEAL", null]);
  });

  it("asks again for a subject asked on a later turn", async () => {
    const resolveRings = server([]);
    const lookup = batchedRingLookup(resolveRings);

    await lookup("bob");
    await lookup("bob");

    expect(resolveRings).toHaveBeenCalledTimes(2);
  });

  it("splits a batch at the server's limit of a hundred", async () => {
    const resolveRings = server([]);
    const lookup = batchedRingLookup(resolveRings);
    const subjects = Array.from(
      { length: 150 },
      (_, index) => `user-${String(index).padStart(3, "0")}`,
    );

    await Promise.all(subjects.map(lookup));

    expect(resolveRings.mock.calls.map(([ids]) => ids.length)).toEqual([
      100, 50,
    ]);
  });

  it("fails every subject of a batch the server fails", async () => {
    const lookup = batchedRingLookup(() =>
      Promise.reject(new Error("rings down")),
    );

    await expect(
      Promise.allSettled([lookup("bob"), lookup("carol")]),
    ).resolves.toEqual([
      { status: "rejected", reason: new Error("rings down") },
      { status: "rejected", reason: new Error("rings down") },
    ]);
  });
});
