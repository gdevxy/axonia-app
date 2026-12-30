import { afterEach, describe, expect, it, vi } from "vitest";

import { jsonResponse, urlOf } from "@/test/fetch";

import { httpHubsGateway } from "./http-hubs-gateway";

describe("httpHubsGateway", () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("lists the public directory with the search term", async () => {
    // given
    const spy = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse([
        {
          id: "01hzid",
          address: "rust",
          name: "Rust",
          tagline: null,
          memberCount: 3,
        },
      ]),
    );

    // when
    const actual = await httpHubsGateway.directory("ru");

    // then
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain("/public/hubs?q=ru");
    expect(actual).toEqual([
      {
        id: "01hzid",
        address: "rust",
        name: "Rust",
        tagline: null,
        memberCount: 3,
      },
    ]);
  });

  it("previews a hub with card-shaped facts only, no community list", async () => {
    // given
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse({
        id: "01hzid",
        address: "rust",
        name: "Rust",
        tagline: null,
        memberCount: 3,
      }),
    );

    // when
    const actual = await httpHubsGateway.preview("rust");

    // then
    expect(actual).toEqual({
      id: "01hzid",
      address: "rust",
      name: "Rust",
      tagline: null,
      memberCount: 3,
    });
    expect(actual).not.toHaveProperty("communities");
  });

  it("creates a hub", async () => {
    // given
    const spy = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse({
        id: "01hzid",
        address: "rust",
        name: "Rust",
        visibility: "PUBLIC",
        tagline: null,
        memberCount: 1,
      }),
    );

    // when
    const actual = await httpHubsGateway.create({
      name: "Rust",
      visibility: "PUBLIC",
    });

    // then
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain("/axonia/hubs");
    expect(actual.id).toBe("01hzid");
  });

  it("joins a hub", async () => {
    // given
    const spy = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse({
        id: "01hzid",
        address: "rust",
        name: "Rust",
        visibility: "PUBLIC",
        tagline: null,
        memberCount: 2,
      }),
    );

    // when
    await httpHubsGateway.join("01hzid");

    // then
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain("/axonia/hubs/01hzid/join");
  });

  it("removes a hub", async () => {
    // given
    const spy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 204 }));

    // when
    await httpHubsGateway.remove("01hzid");

    // then
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain("/axonia/hubs/01hzid");
    expect(spy.mock.calls[0]?.[1]).toMatchObject({ method: "DELETE" });
  });
});
