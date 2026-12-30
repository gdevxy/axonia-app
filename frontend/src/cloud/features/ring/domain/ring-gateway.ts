import type { Ring, WornRing } from "./ring";

/** Port for avatar rings, none of which depends on an organization. Implemented by the HTTP adapter. */
export interface RingGateway {
  ownRing(): Promise<Ring | null>;
  /** Puts a ring on, or takes it off with `null`. */
  wearRing(ring: Ring | null): Promise<void>;
  /** The rings a page's worth of people wear, in one request. */
  resolveRings(ids: string[]): Promise<WornRing[]>;
}
