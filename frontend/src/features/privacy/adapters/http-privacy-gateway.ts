import { apiFetch, apiFetchVoid } from "@/lib/api-client";

import { dataRightsSchema } from "../domain/data-rights";
import type { PrivacyGateway } from "../domain/erasure";
import { erasurePreflightSchema } from "../domain/erasure";

export const httpPrivacyGateway: PrivacyGateway = {
  async dataRights() {
    const data = await apiFetch<unknown>("/axonia/me/data-rights");
    return dataRightsSchema.parse(data);
  },

  async erasurePreflight() {
    const data = await apiFetch<unknown>(
      "/axonia/me/account/erasure-preflight",
    );
    return erasurePreflightSchema.parse(data);
  },

  async eraseAccount() {
    await apiFetchVoid("/axonia/me/account", { method: "DELETE" });
  },
};
