import { apiFetch, apiFetchVoid } from "@/lib/api-client";

import { ownRingSchema, wornRingSchema } from "../domain/ring";
import type { RingGateway } from "../domain/ring-gateway";

const OWN_RING = "/axonia/me/ring";

export const httpRingGateway: RingGateway = {
  async ownRing() {
    return ownRingSchema.parse(await apiFetch<unknown>(OWN_RING)).ring;
  },
  async wearRing(ring) {
    await apiFetchVoid(
      OWN_RING,
      ring === null
        ? { method: "DELETE" }
        : { method: "PUT", body: JSON.stringify({ ring }) },
    );
  },
  async resolveRings(ids) {
    const data = await apiFetch<unknown>(
      `/axonia/rings?ids=${ids.map(encodeURIComponent).join(",")}`,
    );
    return wornRingSchema.array().parse(data);
  },
};
