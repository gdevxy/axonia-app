import { usePeopleSearch } from "@/features/community/api/use-membership";
import { useExpertiseAreas } from "@/features/expertise/api/use-expertise-areas";
import { useMapContributions } from "@/features/expertise/api/use-map-contributions";
import { NO_CONTRIBUTIONS } from "@/features/expertise/domain/subject-content";
import {
  type Hit,
  type HitGroup,
  personHits,
  subjectHits,
  talkHits,
} from "@/features/find/domain/find";
import { useArtifacts } from "@/features/knowledge/api/use-artifacts";
import type { Artifact } from "@/features/knowledge/domain/artifact";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";
import { useStrands } from "@/features/strands/api/use-strands";
import {
  failedToLoad,
  type RetryableRead,
  retryOfFailed,
} from "@/lib/failed-to-load";

const LIBRARY_HITS = 6;

function artifactHit(slug: string, artifact: Artifact): Omit<Hit, "strand"> {
  return {
    id: `artifact-${artifact.id}`,
    title: artifact.title,
    detail: artifact.type,
    to: `/communities/${slug}/library?q=${encodeURIComponent(artifact.title)}`,
  };
}

interface Found {
  readonly groups: readonly HitGroup[];
  /** Something is still being asked, so an empty answer is not yet one. */
  readonly isSearching: boolean;
  /** Asks again for what could not be loaded, when something could not. */
  readonly failure: RetryableRead | null;
}

/** Everything a community said, captured or knows that carries the text. */
export function useFind(slug: string, text: string): Found {
  const guild = useStrands(slug);
  const areas = useExpertiseAreas(slug);
  const contributions = useMapContributions(slug, true);
  const library = useArtifacts(slug, { q: text, size: LIBRARY_HITS });
  const people = usePeopleSearch(slug, text);
  const strandOf = useStrandOfTags(slug);

  const reads = [guild, areas, contributions, library, people];
  const given = contributions.data ?? NO_CONTRIBUTIONS;
  const members = (people.data ?? []).filter(({ member }) => member);
  const tags = (areas.data ?? []).map((area) => area.canonicalTag);
  const groups: HitGroup[] = [
    { title: "Subjects", hits: subjectHits(slug, text, guild.data, tags) },
    { title: "Talks", hits: talkHits(slug, text, given, guild.data) },
    {
      title: "Library",
      hits: (library.data?.content ?? []).map((artifact) => ({
        ...artifactHit(slug, artifact),
        strand: strandOf(artifact.tags),
      })),
    },
    { title: "People", hits: personHits(slug, members, given) },
  ];
  return {
    groups: groups.filter(({ hits }) => hits.length > 0),
    isSearching: reads.some((read) => !failedToLoad(read) && read.isLoading),
    failure: reads.some(failedToLoad) ? retryOfFailed(reads) : null,
  };
}
