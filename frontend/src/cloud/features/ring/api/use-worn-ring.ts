import { useQuery } from "@tanstack/react-query";

import { httpRingGateway } from "../adapters/http-ring-gateway";
import type { Ring } from "../domain/ring";
import { ringKeys } from "./query-keys";
import { batchedRingLookup } from "./ring-batch";

const FIVE_MINUTES = 5 * 60 * 1000;

const lookupRing = batchedRingLookup((ids) =>
  httpRingGateway.resolveRings(ids),
);

/**
 * The ring one person wears, `undefined` until it is known. Every avatar a page draws asks in the
 * same turn, so the page sends one request. A failed lookup reads as no ring for the same five
 * minutes: a ring is decoration, and every avatar mounting meanwhile would otherwise ask again.
 */
export function useWornRing(subject: string): Ring | null | undefined {
  return useQuery({
    queryKey: ringKeys.worn(subject),
    queryFn: () => lookupRing(subject).catch(() => null),
    staleTime: FIVE_MINUTES,
  }).data;
}
