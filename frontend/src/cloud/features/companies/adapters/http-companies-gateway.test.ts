import { afterEach, describe, expect, it, vi } from "vitest";

import { bodyOf, jsonResponse, stubFetchJson, urlOf } from "@/test/fetch";

import { httpCompaniesGateway as gateway } from "./http-companies-gateway";

const LINK = { code: "abc", expiresAt: "2027-01-17T12:00:00Z" };

function called(spy: ReturnType<typeof stubFetchJson>) {
  const [input, init] = spy.mock.calls[0] ?? [];
  return `${init?.method ?? "GET"} ${new URL(urlOf(input), "http://localhost").pathname}`;
}

afterEach(() => vi.restoreAllMocks());

describe("httpCompaniesGateway", () => {
  it("opens a company with its first community", async () => {
    // given
    const opened = {
      id: "northwind-id",
      name: "Northwind",
      communitySlug: "platform-guild",
    };
    const spy = stubFetchJson(opened, 201);
    const input = { name: "Northwind", communityName: "Platform Guild" };

    // when
    const actual = await gateway.open(input);

    // then
    expect(called(spy)).toBe("POST /axonia/companies");
    expect(bodyOf(spy)).toEqual(input);
    expect(actual).toEqual(opened);
  });

  it("reads the company of the session", async () => {
    // given
    const company = {
      openedByPerson: true,
      inviteLinks: true,
      companyLogin: false,
      loginConnected: false,
    };
    const spy = stubFetchJson(company);

    // when
    const actual = await gateway.current();

    // then
    expect(called(spy)).toBe("GET /axonia/companies/current");
    expect(actual).toEqual(company);
  });

  it("switches invite links", async () => {
    // given
    const spy = stubFetchJson(null, 204);

    // when
    await gateway.switchInviteLinks(false);

    // then
    expect(called(spy)).toBe("PUT /axonia/companies/current/invite-links");
    expect(bodyOf(spy)).toEqual({ enabled: false });
  });

  it.each([{ link: LINK }, { link: null }])(
    "reads the held link: %o",
    async (body) => {
      // given
      const spy = stubFetchJson(body);

      // when
      const actual = await gateway.inviteLink();

      // then
      expect(called(spy)).toBe("GET /axonia/companies/current/invite-link");
      expect(actual).toEqual(body.link);
    },
  );

  it("makes the link", async () => {
    // given
    const spy = stubFetchJson({ link: LINK });

    // when
    const actual = await gateway.makeInviteLink();

    // then
    expect(called(spy)).toBe("POST /axonia/companies/current/invite-link");
    expect(actual).toEqual(LINK);
  });

  it("resets the link", async () => {
    // given
    const spy = stubFetchJson({ link: LINK });

    // when
    const actual = await gateway.resetInviteLink();

    // then
    expect(called(spy)).toBe(
      "POST /axonia/companies/current/invite-link/reset",
    );
    expect(actual).toEqual(LINK);
  });

  it("deletes the company by its name", async () => {
    // given
    const spy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(jsonResponse(null, 204));

    // when
    await gateway.remove("northwind-id", "Northwind");

    // then
    expect(called(spy)).toBe("DELETE /axonia/companies/northwind-id");
    expect(bodyOf(spy)).toEqual({ name: "Northwind" });
  });
});
