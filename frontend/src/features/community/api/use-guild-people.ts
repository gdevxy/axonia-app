import { useMemo } from "react";

import { useEveryMember } from "@/features/community/api/use-membership";
import {
  guildPeople,
  type GuildPerson,
  subjectsByPerson,
} from "@/features/community/domain/people";
import { useMapContributions } from "@/features/expertise/api/use-map-contributions";
import { useOpenDoors } from "@/features/expertise/api/use-open-doors";
import { NO_CONTRIBUTIONS } from "@/features/expertise/domain/subject-content";
import { useUsers } from "@/features/identity/api/use-users";
import { useStrands } from "@/features/strands/api/use-strands";
import type { Strand } from "@/features/strands/domain/strands";
import { strandByTag } from "@/features/strands/domain/subjects";

const NO_STRANDS: readonly Strand[] = [];
const NO_PLACES: ReadonlyMap<string, number> = new Map();

/**
 * Everyone in the guild with what they spoke about and take questions on. The roster and its names
 * are waited for; what is known about each person joins them when it arrives, and a read of it that
 * fails leaves the roster standing.
 */
export function useGuildPeople(slug: string) {
  const roster = useEveryMember(slug);
  const members = roster.data?.content;
  const names = useUsers((members ?? []).map(({ userId }) => userId));
  const guild = useStrands(slug).data;
  const contributions = useMapContributions(slug, true).data;
  const areas = useOpenDoors(slug).data;

  const people = useMemo<GuildPerson[] | undefined>(() => {
    if (members === undefined) return undefined;
    if (members.length > 0 && names.data === undefined) return undefined;
    return guildPeople(
      members,
      names.data ?? {},
      subjectsByPerson(
        contributions ?? NO_CONTRIBUTIONS,
        guild === undefined ? NO_PLACES : strandByTag(guild),
      ),
      areas ?? [],
    );
  }, [members, names.data, guild, contributions, areas]);

  return { people, strands: guild?.strands ?? NO_STRANDS, roster, names };
}
