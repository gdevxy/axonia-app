import { drawnColumn } from "@/components/nerve/nerve-data";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";
import { useStrands } from "@/features/strands/api/use-strands";
import { currentColumn } from "@/features/strands/domain/strands";

/** A light's way along one strand, between two sessions. */
export interface LightRun {
  readonly strand: number;
  readonly name: string;
  readonly fromColumn: number;
  readonly toColumn: number;
}

/** How many sessions back a light sets out from. */
const RUN_UP = 9;

/** The way along the strand some tags belong to, up to the session they came from or to today. */
export function useStrandRun(
  slug: string,
): (tags: readonly string[], sessionId: number | null) => LightRun | null {
  const sessions = useStrands(slug).data?.sessions;
  const strandOf = useStrandOfTags(slug);
  return (tags, sessionId) => {
    const found = strandOf(tags);
    if (found === null || sessions === undefined) return null;
    const held = sessions.findIndex(({ id }) => id === sessionId);
    const toColumn = drawnColumn(
      sessions.length,
      held === -1 ? currentColumn(sessions) : held,
    );
    return {
      strand: found.index,
      name: found.strand.name,
      fromColumn: Math.max(0, toColumn - RUN_UP),
      toColumn,
    };
  };
}
