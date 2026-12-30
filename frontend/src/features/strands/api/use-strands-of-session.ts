import { useMemo } from "react";

import type { StrandPlace } from "@/components/woven/strand-paint";
import { useStrands } from "@/features/strands/api/use-strands";

const NONE: readonly StrandPlace[] = [];

/** Finds the strands that ran through a session, the one it spoke most about first. */
export function useStrandsOfSession(
  slug: string,
): (sessionId: number | null) => readonly StrandPlace[] {
  const guild = useStrands(slug).data;
  return useMemo(() => {
    const count = guild?.strands.length ?? 0;
    const known = new Map(
      (guild?.sessions ?? []).map(({ id, talks }) => [
        id,
        [...talks]
          .sort((a, b) => b.count - a.count)
          .map(({ strand }) => ({ index: strand, count })),
      ]),
    );
    return (sessionId) =>
      (sessionId === null ? undefined : known.get(sessionId)) ?? NONE;
  }, [guild]);
}
