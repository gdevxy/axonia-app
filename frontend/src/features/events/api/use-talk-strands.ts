import { useMemo } from "react";

import type { Session } from "@/features/events/domain/session";
import { strandBySlot, talksOf } from "@/features/events/domain/talk-strands";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";
import { useStrands } from "@/features/strands/api/use-strands";

export interface TalkStrand {
  readonly index: number;
  readonly count: number;
  readonly name: string;
}

const NONE: ReadonlyMap<number, TalkStrand> = new Map();

/** Which strand of the guild each talk of a session runs on, by slot id. */
export function useTalkStrands(
  slug: string,
  session: Session | null,
): ReadonlyMap<number, TalkStrand> {
  const guild = useStrands(slug).data;
  const strandOfTags = useStrandOfTags(slug);
  return useMemo(() => {
    if (guild === undefined || session === null) return NONE;
    const threaded = guild.sessions.find(({ id }) => id === session.id);
    const strands = strandBySlot(
      talksOf(session),
      threaded?.talks.map(({ strand }) => strand) ?? [],
      (tags) => strandOfTags(tags)?.index ?? null,
    );
    return new Map(
      [...strands].map(([slotId, index]) => [
        slotId,
        {
          index,
          count: guild.strands.length,
          name: guild.strands[index]?.name ?? "",
        },
      ]),
    );
  }, [guild, session, strandOfTags]);
}
