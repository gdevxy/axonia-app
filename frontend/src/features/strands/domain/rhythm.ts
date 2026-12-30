import { z } from "zod";

import type { NerveData } from "@/components/nerve/nerve-data";

const communityRhythmSchema = z.object({
  communityId: z.number(),
  slug: z.string(),
  name: z.string(),
  months: z.array(
    z.object({
      /** `2026-01` */
      month: z.string(),
      sessions: z.number().int().positive(),
    }),
  ),
});

export const organizationRhythmSchema = z.array(communityRhythmSchema);
export type CommunityRhythm = z.infer<typeof communityRhythmSchema>;

function monthIndex(month: string): number {
  const [year = "0", part = "1"] = month.split("-");
  return Number(year) * 12 + Number(part) - 1;
}

export interface WovenStrand extends CommunityRhythm {
  readonly sessions: number;
  /** How many communities one strand stands for, when there are more than can be told apart. */
  readonly folded: number;
}

const sessionsOf = (community: CommunityRhythm) =>
  community.months.reduce((sum, { sessions }) => sum + sessions, 0);

function foldTogether(communities: readonly CommunityRhythm[]): WovenStrand {
  const perMonth = new Map<string, number>();
  for (const { month, sessions } of communities.flatMap((c) => c.months)) {
    perMonth.set(month, (perMonth.get(month) ?? 0) + sessions);
  }
  return {
    communityId: 0,
    slug: "",
    name: `${communities.length} more`,
    months: [...perMonth].map(([month, sessions]) => ({ month, sessions })),
    sessions: communities.reduce((sum, c) => sum + sessionsOf(c), 0),
    folded: communities.length,
  };
}

/**
 * The communities that have met, each as one strand. Past `limit` the ones that met most keep
 * their own, in the order they came, and all others run together in the last.
 */
export function wovenStrands(
  communities: readonly CommunityRhythm[],
  limit: number,
): WovenStrand[] {
  const met = communities.filter((community) => community.months.length > 0);
  const alone = (community: CommunityRhythm): WovenStrand => ({
    ...community,
    sessions: sessionsOf(community),
    folded: 1,
  });
  if (met.length <= limit) return met.map(alone);
  const busiest = new Set(
    [...met].sort((a, b) => sessionsOf(b) - sessionsOf(a)).slice(0, limit - 1),
  );
  return [
    ...met.filter((community) => busiest.has(community)).map(alone),
    foldTogether(met.filter((community) => !busiest.has(community))),
  ];
}

/** One strand per community and one column per month, up to `now`; null before anybody met. */
export function organizationNerve(
  communities: readonly CommunityRhythm[],
  now: Date,
): NerveData | null {
  const all = communities.flatMap((community) =>
    community.months.map(({ month }) => monthIndex(month)),
  );
  if (all.length === 0) return null;
  const first = Math.min(...all);
  const current = now.getUTCFullYear() * 12 + now.getUTCMonth();
  const length = Math.max(...all, current) - first + 1;
  const columns = Array.from({ length }, () => communities.map(() => 0));
  communities.forEach((community, strand) => {
    for (const { month, sessions } of community.months) {
      const column = columns[monthIndex(month) - first];
      if (column !== undefined) column[strand] = sessions;
    }
  });
  return {
    strands: communities.map((community) => community.name),
    columns,
    now: Math.max(0, current - first),
  };
}
