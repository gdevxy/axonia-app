import { afterEach, describe, expect, it, vi } from "vitest";

import { bodyOf, stubFetchJson, urlOf } from "@/test/fetch";

import { httpMembersGateway } from "./http-members-gateway";

const PRESENT = {
  state: "PRESENT",
  directoryManaged: false,
  lastOwner: false,
  resettableInvites: true,
};

afterEach(() => {
  vi.restoreAllMocks();
});

describe("httpMembersGateway", () => {
  it("reads where a person stands", async () => {
    // given
    const fetchSpy = stubFetchJson(PRESENT);

    // when
    const actual = await httpMembersGateway.standing("a/b");

    // then
    expect(actual).toEqual(PRESENT);
    expect(urlOf(fetchSpy.mock.calls[0]?.[0])).toMatch(
      /\/axonia\/members\/a%2Fb\/membership$/,
    );
  });

  it("removes a person and says whether the invite link goes too", async () => {
    // given
    const fetchSpy = stubFetchJson(null, 204);

    // when
    await httpMembersGateway.remove({ userId: "bob", resetInvites: true });

    // then
    expect(urlOf(fetchSpy.mock.calls[0]?.[0])).toMatch(
      /\/axonia\/members\/bob\/removal$/,
    );
    expect(fetchSpy.mock.calls[0]?.[1]?.method).toBe("POST");
    expect(bodyOf(fetchSpy)).toEqual({ resetInvites: true });
  });

  it.each([
    {
      act: "lets a person back in",
      call: () => httpMembersGateway.letBackIn("bob"),
      path: /\/axonia\/members\/bob\/removal$/,
    },
    {
      act: "leaves the organization",
      call: () => httpMembersGateway.leave(),
      path: /\/axonia\/me\/membership$/,
    },
  ])("$act with a DELETE", async ({ call, path }) => {
    // given
    const fetchSpy = stubFetchJson(null, 204);

    // when
    await call();

    // then
    expect(urlOf(fetchSpy.mock.calls[0]?.[0])).toMatch(path);
    expect(fetchSpy.mock.calls[0]?.[1]?.method).toBe("DELETE");
  });
});
