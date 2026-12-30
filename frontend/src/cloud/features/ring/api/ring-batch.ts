import type { Ring, WornRing } from "../domain/ring";

/** `GET /rings` refuses more ids than this in one request. */
const RING_BATCH_LIMIT = 100;

type Waiter = Readonly<{
  resolve: (ring: Ring | null) => void;
  reject: (reason: unknown) => void;
}>;

type Pending = Map<string, Waiter[]>;

async function settle(
  resolveRings: (ids: string[]) => Promise<WornRing[]>,
  subjects: string[],
  pending: Pending,
): Promise<void> {
  try {
    const worn = await resolveRings(subjects);
    const rings = new Map(worn.map((one) => [one.subject, one.ring]));
    for (const subject of subjects) {
      for (const waiter of pending.get(subject) ?? []) {
        waiter.resolve(rings.get(subject) ?? null);
      }
    }
  } catch (reason) {
    for (const subject of subjects) {
      for (const waiter of pending.get(subject) ?? []) waiter.reject(reason);
    }
  }
}

/**
 * One ring per subject for the caller, one request per page for the server: every subject asked
 * for in the same turn of the event loop rides one `GET /rings`, sorted so the same people ask the
 * same question. A subject the server serves no ring answers `null`, which is the ordinary case.
 */
export function batchedRingLookup(
  resolveRings: (ids: string[]) => Promise<WornRing[]>,
): (subject: string) => Promise<Ring | null> {
  let pending: Pending = new Map();

  function flush(): void {
    const batch = pending;
    pending = new Map();
    const subjects = [...batch.keys()].sort((a, b) => a.localeCompare(b));
    for (let start = 0; start < subjects.length; start += RING_BATCH_LIMIT) {
      void settle(
        resolveRings,
        subjects.slice(start, start + RING_BATCH_LIMIT),
        batch,
      );
    }
  }

  return (subject) =>
    new Promise((resolve, reject) => {
      if (pending.size === 0) setTimeout(flush, 0);
      pending.set(subject, [
        ...(pending.get(subject) ?? []),
        { resolve, reject },
      ]);
    });
}
