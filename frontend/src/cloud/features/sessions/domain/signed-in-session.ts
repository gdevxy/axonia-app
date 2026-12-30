import { z } from "zod";

/**
 * One session the identity provider is holding open for a member, as that member sees it.
 *
 * The identity provider itself records an address and two timestamps and nothing else: there is
 * no user agent and no device name on a session representation at all. The device here is not
 * read back from it but observed by axonia, from the requests a session makes, and is absent for
 * any session it never got to observe.
 *
 * `ipAddress` and `deviceLabel` are both nullish for that reason, and a row missing either still
 * has to render rather than take the page down.
 */
const signedInSessionSchema = z.object({
  id: z.string(),
  ipAddress: z.string().nullish(),
  startedAt: z.string(),
  lastSeenAt: z.string(),
  /** Stamped true by the backend on the one row matching the caller's own token. */
  current: z.boolean(),
  deviceLabel: z.string().nullish(),
});

export type SignedInSession = z.infer<typeof signedInSessionSchema>;

/**
 * Parses the list one row at a time and keeps the rows that parse.
 *
 * The backend deliberately tolerates a row whose id or `lastSeenAt` is null and sorts it last
 * rather than failing the request: its comparator says so with `nullsLast` on both keys. Parsing
 * the array as a single unit would undo that decision from the other end - one degraded row would
 * throw, and the good rows the backend went out of its way to preserve would be replaced by an
 * error state. Dropping just that row mirrors what the backend does, and a row with no id could
 * not have been ended anyway.
 *
 * Two payloads still throw, because tolerance here is for one bad row among good ones and not for
 * a contract that has moved. One is a payload that is not an array at all. The other is a
 * non-empty array in which nothing parsed: this page's empty state tells a member there is
 * nothing to end, so swallowing that would show somebody who has just lost a laptop a calm "no
 * sessions" and no way to act. An error state is recoverable; a false negative about a security
 * fact is not. A genuinely empty array is an honest answer and passes through.
 */
export function parseSignedInSessions(data: unknown): SignedInSession[] {
  const rows = z.array(z.unknown()).parse(data);
  const parsed = rows.flatMap((row) => {
    const result = signedInSessionSchema.safeParse(row);
    return result.success ? [result.data] : [];
  });
  if (rows.length > 0 && parsed.length === 0) {
    throw new Error(
      "No signed-in session row could be parsed: the sessions contract has changed.",
    );
  }
  return parsed;
}

/** The recorded address, or null where the identity provider kept none. Normalised here so every
 *  caller branches on one shape instead of on null in one place and undefined in another. */
export function sessionAddress(session: SignedInSession): string | null {
  return session.ipAddress ?? null;
}

/** The device the session was reached from, or null where axonia never got to observe one.
 *  Normalised here so every caller branches on one shape rather than on null in one place and
 *  undefined in another, exactly as `sessionAddress` does. */
export function sessionDevice(session: SignedInSession): string | null {
  return session.deviceLabel ?? null;
}
