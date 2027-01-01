import { apiFetch, apiFetchVoid } from "@/lib/api-client";
import { buildQuery } from "@/lib/query";

import type { CreateHubInput } from "../domain/hub";
import { hubSchema, publicHubSummarySchema } from "../domain/hub";
import type { HubsGateway } from "../domain/hubs-gateway";
import type { CreateInviteInput } from "../domain/invite";
import {
  invitePreviewSchema,
  inviteSchema,
  joinedByInviteSchema,
} from "../domain/invite";

// /public/hubs is served anonymously by the backend; apiFetch simply omits the
// Authorization header when no token is published — same client, both worlds.
export const httpHubsGateway: HubsGateway = {
  async directory(query) {
    const data = await apiFetch<unknown>(
      `/public/hubs${buildQuery({ q: query })}`,
    );
    return publicHubSummarySchema.array().parse(data);
  },

  async preview(address) {
    const data = await apiFetch<unknown>(
      `/public/hubs/${encodeURIComponent(address)}`,
    );
    return publicHubSummarySchema.parse(data);
  },

  async create(input: CreateHubInput) {
    const data = await apiFetch<unknown>("/axonia/hubs", {
      method: "POST",
      body: JSON.stringify(input),
    });
    return hubSchema.parse(data);
  },

  async join(id) {
    const data = await apiFetch<unknown>(
      `/axonia/hubs/${encodeURIComponent(id)}/join`,
      {
        method: "POST",
      },
    );
    return hubSchema.parse(data);
  },

  async remove(id) {
    await apiFetchVoid(`/axonia/hubs/${encodeURIComponent(id)}`, {
      method: "DELETE",
    });
  },

  async createInvite(id, input: CreateInviteInput) {
    const data = await apiFetch<unknown>(
      `/axonia/hubs/${encodeURIComponent(id)}/invites`,
      { method: "POST", body: JSON.stringify(input) },
    );
    return inviteSchema.parse(data);
  },

  async listInvites(id) {
    const data = await apiFetch<unknown>(
      `/axonia/hubs/${encodeURIComponent(id)}/invites`,
    );
    return inviteSchema.array().parse(data);
  },

  async revokeInvite(id, inviteId) {
    await apiFetchVoid(
      `/axonia/hubs/${encodeURIComponent(id)}/invites/${inviteId}`,
      { method: "DELETE" },
    );
  },

  async invitePreview({ code, community }) {
    const data = await apiFetch<unknown>(
      `/public/invites/${encodeURIComponent(code)}${buildQuery({ community })}`,
    );
    return invitePreviewSchema.parse(data);
  },

  async acceptInvite({ code, community }) {
    const data = await apiFetch<unknown>(
      `/axonia/invites/${encodeURIComponent(code)}/accept${buildQuery({ community })}`,
      { method: "POST" },
    );
    return joinedByInviteSchema.parse(data);
  },
};
