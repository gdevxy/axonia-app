import { useMemo } from "react";

import { useStrands } from "@/features/strands/api/use-strands";
import type { GuildStrands, Strand } from "@/features/strands/domain/strands";
import { strandMatcher } from "@/features/strands/domain/subjects";

type StrandOfTags = (tags: readonly string[]) => FoundStrand | null;

interface FoundStrand {
  readonly index: number;
  readonly count: number;
  readonly strand: Strand;
}

function finderIn(guild: GuildStrands | undefined): StrandOfTags {
  if (guild === undefined) return () => null;
  const { strands } = guild;
  const placeOf = strandMatcher(guild);
  return (tags) => {
    const index = placeOf(tags);
    const strand = index === null ? undefined : strands[index];
    return index === null || strand === undefined
      ? null
      : { index, count: strands.length, strand };
  };
}

/** Finds the strand something with these tags belongs to; null for what matches none. */
export function useStrandOfTags(slug: string): StrandOfTags {
  const guild = useStrands(slug).data;
  return useMemo(() => finderIn(guild), [guild]);
}
