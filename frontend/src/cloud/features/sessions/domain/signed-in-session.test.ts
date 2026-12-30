import { describe, expect, it } from "vitest";

import {
  parseSignedInSessions,
  sessionDevice,
} from "@/cloud/features/sessions/domain/signed-in-session";

const row = {
  id: "session-a",
  ipAddress: "203.0.113.7",
  startedAt: "2026-08-31T09:00:00Z",
  lastSeenAt: "2026-08-31T10:00:00Z",
  current: false,
};

describe("signed-in session device", () => {
  it("keeps the device the backend named the session by", () => {
    const [parsed] = parseSignedInSessions([
      { ...row, deviceLabel: "Chrome on macOS" },
    ]);

    expect(sessionDevice(parsed!)).toBe("Chrome on macOS");
  });

  it("reads a row recorded before devices were as having none", () => {
    const [parsed] = parseSignedInSessions([row]);

    expect(sessionDevice(parsed!)).toBeNull();
  });

  it("drops a row whose device is the only unreadable thing about it", () => {
    // A lone bad-device row with nothing else in the payload would trip
    // parseSignedInSessions's "nothing parsed at all" guard and throw, by
    // design: that guard exists so a member who has just lost a device is
    // never shown a false "no sessions" over a contract that has moved. A
    // second, good row keeps this test inside "one bad row among good ones",
    // the case the strict parse is actually meant to cover.
    const actual = parseSignedInSessions([
      row,
      { ...row, id: "session-b", deviceLabel: 42 },
    ]);

    expect(actual).toEqual([row]);
  });
});
