/**
 * The two ends of one value: the day an administrator picks for a succession's end, and the day that
 * value is read back as.
 *
 * The field is a calendar date, because a window's end is a day a customer agrees with their identity
 * team; the column is an instant, because everything else axonia stamps is one. So the day is written
 * as the last instant of itself in UTC, and it has to be read back in UTC too. Rendering it in the
 * viewer's zone turns 23:59:59Z into the small hours of the next day for every reader east of UTC -
 * an administrator in Zurich picking 1 December sees a card saying 2 December - and the unit suite is
 * structurally blind to it, being pinned to a zone west of UTC on purpose.
 *
 * Written as a pair rather than as a formatter beside the form and another beside the card, because
 * the two are only correct together: fixing the zone at one end and not the other is exactly the
 * defect this closes.
 */

import type { ConnectionSuccession } from "@/cloud/features/sso/domain/connection-succession";
import { hasUnroutedDomain } from "@/cloud/features/sso/domain/declared-domains";

/** The picked day as the backend takes it: the last instant of that day, in UTC. */
export function endOfDayUtc(day: string): string {
  return `${day}T23:59:59Z`;
}

/**
 * That instant as the day it names, in the zone it was written in. An unreadable one is printed as it
 * came.
 *
 * The formatter is built per call rather than once at module scope, which is not a style choice: a
 * formatter built at import time resolves its zone then, and a drive that moves the zone to check
 * this rule would be measuring the zone the test file was loaded in.
 */
export function windowDay(iso: string): string {
  const at = new Date(iso);
  if (Number.isNaN(at.getTime())) {
    return iso;
  }
  return new Intl.DateTimeFormat("en-GB", {
    dateStyle: "long",
    timeZone: "UTC",
  }).format(at);
}

/**
 * Whether what a close could not reach is still running, which is the one state in which the row,
 * the provider and the console genuinely disagree.
 *
 * `SuccessionService.close` re-provisions the providers of the domains a connection currently routes
 * and no others, so a provider serving a domain whose proof has lapsed keeps all three
 * `axonia.succeeds*` keys until the end the window was originally given. The connection's own health
 * check cannot report it, because it asserts over the same routes the close wrote, so the console is
 * the only place an administrator can learn of it - and only until that end passes, after which the
 * authenticator fails closed on its own and the fact stops being one.
 */
export function residualIsStillRunning(
  succession: ConnectionSuccession,
  declaredDomains: readonly string[],
  routedDomains: readonly string[],
  now: Date,
): boolean {
  if (succession.closedAt === null || succession.closesAt === null) {
    return false;
  }
  if (!hasUnroutedDomain(declaredDomains, routedDomains)) {
    return false;
  }
  return new Date(succession.closesAt) > now;
}
