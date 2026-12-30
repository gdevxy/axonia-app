import { afterEach, describe, expect, it, vi } from "vitest";

import { httpStrandsGateway } from "@/features/strands/adapters/http-strands-gateway";
import { stubFetchJson, urlOf } from "@/test/fetch";

describe("httpStrandsGateway", () => {
  afterEach(() => vi.restoreAllMocks());

  it("reads a community's strands", async () => {
    // given
    const strands = {
      named: false,
      strands: [{ key: "tag:css", name: "css", talks: 2, lastAt: null }],
      sessions: [
        {
          id: 4,
          title: null,
          at: "2026-11-01T09:00:00Z",
          seriesTimeZone: "Europe/Zurich",
          state: "HELD",
          talks: [{ strand: 0, count: 2 }],
        },
      ],
      matching: { subjects: [["css"]], aliases: { stylesheets: "css" } },
    };
    const spy = stubFetchJson(strands);

    // when
    const read = await httpStrandsGateway.strands("guild");

    // then
    expect(read).toEqual(strands);
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain(
      "/axonia/communities/guild/strands",
    );
  });

  it("reads the rhythm of every community", async () => {
    // given
    const rhythm = [
      {
        communityId: 1,
        slug: "guild",
        name: "Guild",
        months: [{ month: "2026-11", sessions: 2 }],
      },
    ];
    const spy = stubFetchJson(rhythm);

    // when
    const read = await httpStrandsGateway.rhythm();

    // then
    expect(read).toEqual(rhythm);
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain("/axonia/lobby/rhythm");
  });

  it("refuses an answer of another shape", async () => {
    // given
    stubFetchJson({ strands: "none" });

    // then
    await expect(httpStrandsGateway.strands("guild")).rejects.toThrow();
  });
});
