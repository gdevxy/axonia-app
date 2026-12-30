import type { CommunityRhythm } from "@/features/strands/domain/rhythm";
import type { GuildStrands } from "@/features/strands/domain/strands";

export interface StrandsGateway {
  strands(slug: string): Promise<GuildStrands>;
  rhythm(): Promise<CommunityRhythm[]>;
}
