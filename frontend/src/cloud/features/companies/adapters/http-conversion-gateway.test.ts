import { afterEach, describe, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api-client";
import { bodyOf, stubFetchJson, urlOf } from "@/test/fetch";

import {
  MembersChangedError,
  OtherOrganizationError,
} from "../domain/conversion";
import { httpConversionGateway as gateway } from "./http-conversion-gateway";

const AMARA = {
  userId: "amara",
  displayName: "Amara Chen",
  avatarUrl: null,
  joinedAt: "2026-10-04T10:00:00Z",
  owner: false,
};
const INPUT = { companyName: "Northwind", seen: ["amara"], removed: [] };

function called(spy: ReturnType<typeof stubFetchJson>) {
  const [input, init] = spy.mock.calls[0] ?? [];
  return `${init?.method ?? "GET"} ${new URL(urlOf(input), "http://localhost").pathname}`;
}

afterEach(() => vi.restoreAllMocks());

describe("httpConversionGateway", () => {
  it("reads who would come along", async () => {
    // given
    const answer = {
      communityName: "Platform Guild",
      visibility: "PUBLIC",
      members: [AMARA],
    };
    const spy = stubFetchJson(answer);

    // when
    const actual = await gateway.read("guild-id");

    // then
    expect(called(spy)).toBe("GET /axonia/hubs/guild-id/conversion");
    expect(actual).toEqual(answer);
  });

  it("converts", async () => {
    // given
    const converted = {
      id: "guild-id",
      name: "Northwind",
      communitySlug: "guild-id",
    };
    const spy = stubFetchJson(converted);

    // when
    const actual = await gateway.convert("guild-id", INPUT);

    // then
    expect(called(spy)).toBe("POST /axonia/hubs/guild-id/conversion");
    expect(bodyOf(spy)).toEqual(INPUT);
    expect(actual).toEqual(converted);
  });

  it("hands over the new list when the members changed", async () => {
    // given
    stubFetchJson(
      { status: 409, code: "members_changed", members: [AMARA] },
      409,
    );

    // when
    const actual: unknown = await gateway
      .convert("guild-id", INPUT)
      .catch((error: unknown) => error);

    // then
    expect(actual).toBeInstanceOf(MembersChangedError);
    expect((actual as MembersChangedError).members).toEqual([AMARA]);
  });

  it.each([400, 403, 404, 500])("passes a %i on as it is", async (status) => {
    // given
    stubFetchJson({ status }, status);

    // when
    const actual: unknown = await gateway
      .convert("guild-id", INPUT)
      .catch((error: unknown) => error);

    // then
    expect(actual).toBeInstanceOf(ApiError);
    expect((actual as ApiError).status).toBe(status);
  });

  it.each([
    ["ENTERPRISE", { id: "guild-id", name: "Northwind" }],
    ["HUB", null],
  ])("reads whether a %s is a company now", async (kind, company) => {
    // given
    const spy = stubFetchJson({ id: "guild-id", name: "Northwind", kind });

    // when
    const actual = await gateway.companyNow("guild-id");

    // then
    expect(called(spy)).toBe("GET /axonia/organizations/current");
    expect(actual).toEqual(company && expect.objectContaining(company));
  });

  it.each(["ENTERPRISE", "HUB"])(
    "takes another organization, a %s, for no answer",
    async (kind) => {
      // given
      stubFetchJson({ id: "circle-id", name: "Data Circle", kind });

      // when
      const actual = gateway.companyNow("guild-id");

      // then
      await expect(actual).rejects.toBeInstanceOf(OtherOrganizationError);
    },
  );

  it.each([
    { communityName: "Platform Guild", companyName: "Northwind" },
    null,
  ])("reads the notice %o", async (notice) => {
    // given
    const spy = stubFetchJson({ notice });

    // when
    const actual = await gateway.notice();

    // then
    expect(called(spy)).toBe("GET /axonia/companies/current/notice");
    expect(actual).toEqual(notice);
  });

  it("closes the notice", async () => {
    // given
    const spy = stubFetchJson(undefined, 204);

    // when
    await gateway.closeNotice();

    // then
    expect(called(spy)).toBe("DELETE /axonia/companies/current/notice");
  });
});
