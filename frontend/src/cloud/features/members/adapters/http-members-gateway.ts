import { apiFetch, apiFetchVoid } from "@/lib/api-client";

import type { MembersGateway } from "../domain/members-gateway";
import { membershipStandingSchema } from "../domain/membership-standing";

const memberPath = (userId: string) =>
  `/axonia/members/${encodeURIComponent(userId)}`;

export const httpMembersGateway: MembersGateway = {
  async standing(userId) {
    const data = await apiFetch<unknown>(`${memberPath(userId)}/membership`);
    return membershipStandingSchema.parse(data);
  },

  async remove({ userId, resetInvites }) {
    await apiFetchVoid(`${memberPath(userId)}/removal`, {
      method: "POST",
      body: JSON.stringify({ resetInvites }),
    });
  },

  async letBackIn(userId) {
    await apiFetchVoid(`${memberPath(userId)}/removal`, { method: "DELETE" });
  },

  async leave() {
    await apiFetchVoid("/axonia/me/membership", { method: "DELETE" });
  },
};
