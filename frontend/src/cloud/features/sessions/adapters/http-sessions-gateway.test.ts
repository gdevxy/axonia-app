import { afterEach, describe, expect, it, vi } from "vitest";

import { httpSessionsGateway } from "@/cloud/features/sessions/adapters/http-sessions-gateway";
import { jsonResponse, stubFetchJson, urlOf } from "@/test/fetch";

const row = {
  id: "sess-1",
  ipAddress: "203.0.113.4",
  startedAt: "2026-08-29T08:00:00Z",
  lastSeenAt: "2026-08-29T10:00:00Z",
  current: true,
  deviceLabel: "Chrome on macOS",
};

afterEach(() => {
  vi.restoreAllMocks();
});

describe("httpSessionsGateway", () => {
  it("reads a bare array, not a paged envelope", async () => {
    const spy = stubFetchJson([row]);

    const actual = await httpSessionsGateway.signedInSessions();

    expect(actual).toEqual([row]);
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain("/axonia/me/sessions");
  });

  it("keeps a row whose address the identity provider never recorded", async () => {
    stubFetchJson([{ ...row, ipAddress: null }]);

    const actual = await httpSessionsGateway.signedInSessions();

    expect(actual[0]?.ipAddress).toBeNull();
  });

  it("keeps a row whose device axonia never observed", async () => {
    stubFetchJson([{ ...row, deviceLabel: null }]);

    const actual = await httpSessionsGateway.signedInSessions();

    expect(actual[0]?.deviceLabel).toBeNull();
  });

  // The backend sorts a row with a null id or a null lastSeenAt last rather than failing the
  // request. Throwing over one of them here would undo that from the other end: the member
  // would lose the good rows too, and see an error where the backend deliberately sent data.
  it("keeps the rows that parse when one row comes back degraded", async () => {
    stubFetchJson([
      row,
      { id: null, ipAddress: "198.51.100.7", current: false },
    ]);

    const actual = await httpSessionsGateway.signedInSessions();

    expect(actual).toEqual([row]);
  });

  it("still rejects a payload that is not a list at all", async () => {
    stubFetchJson({ content: [row] });

    await expect(httpSessionsGateway.signedInSessions()).rejects.toThrow();
  });

  // The empty state tells a member there is nothing to end. Reporting that over a contract that
  // has moved would show somebody who has just lost a laptop a calm "no sessions" and no way to
  // act, which is the one thing this page must never do.
  it("refuses a list where no row parses, rather than reporting no sessions", async () => {
    stubFetchJson([{ sessionId: "sess-1" }, { sessionId: "sess-2" }]);

    await expect(httpSessionsGateway.signedInSessions()).rejects.toThrow();
  });

  it("reports a genuinely empty list as no sessions", async () => {
    stubFetchJson([]);

    await expect(httpSessionsGateway.signedInSessions()).resolves.toEqual([]);
  });

  it("deletes one session by id, reading no body off the 204", async () => {
    const spy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(jsonResponse(null, 204));

    await httpSessionsGateway.endSignedInSession("sess 1/2");

    expect(urlOf(spy.mock.calls[0]?.[0])).toContain(
      "/axonia/me/sessions/sess%201%2F2",
    );
    expect(spy.mock.calls[0]?.[1]?.method).toBe("DELETE");
  });

  it("deletes the whole collection to end every session", async () => {
    const spy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(jsonResponse(null, 204));

    await httpSessionsGateway.endAllSignedInSessions();

    expect(urlOf(spy.mock.calls[0]?.[0])).toMatch(/\/axonia\/me\/sessions$/);
    expect(spy.mock.calls[0]?.[1]?.method).toBe("DELETE");
  });
});
