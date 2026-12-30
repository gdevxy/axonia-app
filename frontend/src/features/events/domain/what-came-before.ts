import { type GuildStrands, REST_KEY } from "@/features/strands/domain/strands";

export interface Earlier {
  readonly strand: number;
  readonly sessionId: number;
  readonly at: string;
  readonly seriesTimeZone: string | null;
}

/**
 * For each subject of a session, the last session before it that took up the same one. Talks
 * without a subject share a strand but nothing else, so theirs leads nowhere.
 */
export function whatCameBefore(
  { strands, sessions }: GuildStrands,
  sessionId: number,
): Earlier[] {
  const place = sessions.findIndex(({ id }) => id === sessionId);
  const session = sessions[place];
  if (session === undefined) return [];
  const before = sessions.slice(0, place).reverse();
  return session.talks.flatMap(({ strand }) => {
    if (strands[strand]?.key === REST_KEY) return [];
    const earlier = before.find(({ talks }) =>
      talks.some((talk) => talk.strand === strand),
    );
    return earlier === undefined
      ? []
      : [
          {
            strand,
            sessionId: earlier.id,
            at: earlier.at,
            seriesTimeZone: earlier.seriesTimeZone,
          },
        ];
  });
}
