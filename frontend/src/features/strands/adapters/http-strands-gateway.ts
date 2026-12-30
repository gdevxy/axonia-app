import { organizationRhythmSchema } from "@/features/strands/domain/rhythm";
import { guildStrandsSchema } from "@/features/strands/domain/strands";
import type { StrandsGateway } from "@/features/strands/domain/strands-gateway";
import { apiFetch } from "@/lib/api-client";

export const httpStrandsGateway: StrandsGateway = {
  async strands(slug) {
    const data = await apiFetch<unknown>(`/axonia/communities/${slug}/strands`);
    return guildStrandsSchema.parse(data);
  },

  async rhythm() {
    const data = await apiFetch<unknown>("/axonia/lobby/rhythm");
    return organizationRhythmSchema.parse(data);
  },
};
