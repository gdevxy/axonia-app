import { useMemo } from "react";
import { useParams } from "react-router-dom";

import { drawnColumn } from "@/components/nerve/nerve-data";
import { NerveVeil } from "@/components/nerve/NerveVeil";
import { useNerveStore } from "@/components/nerve/use-nerve";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { NotFoundPage } from "@/components/patterns/NotFoundPage";
import { PageHeader } from "@/components/patterns/PageHeader";
import { Skeleton } from "@/components/ui/Skeleton";
import { useCommunityCrumbs } from "@/features/community/ui/community-chrome";
import { useMapContributions } from "@/features/expertise/api/use-map-contributions";
import { useOpenDoors } from "@/features/expertise/api/use-open-doors";
import {
  contributionsOn,
  NO_CONTRIBUTIONS,
  peopleOn,
  resourcesOn,
  sessionsByYear,
} from "@/features/expertise/domain/subject-content";
import {
  ON_STRAND,
  subjectState,
} from "@/features/expertise/ui/subjects/subject-words";
import { SubjectAside } from "@/features/expertise/ui/subjects/SubjectAside";
import { SubjectTalks } from "@/features/expertise/ui/subjects/SubjectTalks";
import { useGuildNerve } from "@/features/strands/api/use-guild-nerve";
import { useStrands } from "@/features/strands/api/use-strands";
import {
  type GuildStrands,
  REST_KEY,
  type Strand,
} from "@/features/strands/domain/strands";
import { tagsOfStrand } from "@/features/strands/domain/subjects";
import { failedToLoad, stillLoading } from "@/lib/failed-to-load";
import { plural } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";

function useSubjectContent(slug: string, guild: GuildStrands, index: number) {
  const named = guild.strands[index]?.key !== REST_KEY;
  const contributed = useMapContributions(slug, named);
  const openDoors = useOpenDoors(slug);
  const { data: contributions = NO_CONTRIBUTIONS } = contributed;
  const { data: openAreas } = openDoors;
  const content = useMemo(() => {
    const tags = tagsOfStrand(guild, index);
    const { people } = contributions;
    const items = contributionsOn(tags, contributions);
    return {
      tags,
      years: sessionsByYear(index, guild.sessions, items, people),
      people: peopleOn(tags, items, people, openAreas ?? []),
      resources: resourcesOn(items, people),
    };
  }, [index, guild, contributions, openAreas]);
  return { ...content, named, contributed, openDoors };
}

function OnTheirWay() {
  return (
    <div role="status" aria-label="Loading" className="flex flex-col gap-4">
      {[0, 1, 2].map((row) => (
        <Skeleton key={row} className="h-16" />
      ))}
    </div>
  );
}

/** How much was said and kept, with only the counts that are known. */
function StrandLine({
  strand,
  resources,
  people,
}: Readonly<{ strand: Strand; resources: number; people: number }>) {
  const now = useNow();
  return (
    <p
      className={`text-muted-foreground mt-3 -ml-2.5 w-fit text-lg ${ON_STRAND}`}
    >
      {[
        subjectState(strand, now),
        ...(resources > 0 ? [plural(resources, "resource")] : []),
        ...(people > 0 ? [plural(people, "person")] : []),
      ].join(", ")}
    </p>
  );
}

function SubjectBody({
  slug,
  guild,
  index,
  content,
}: Readonly<{
  slug: string;
  guild: GuildStrands;
  index: number;
  content: ReturnType<typeof useSubjectContent>;
}>) {
  const nerve = useNerveStore();
  const { tags, years, people, resources, named, contributed, openDoors } =
    content;
  if (named && stillLoading(contributed)) {
    return (
      <>
        <OnTheirWay />
        <OnTheirWay />
      </>
    );
  }
  const failed = named && failedToLoad(contributed);
  return (
    <>
      {failed ? (
        <LoadFailed
          inline
          message="Could not load the talks, people and resources of this subject."
          query={contributed}
        />
      ) : (
        <SubjectTalks
          slug={slug}
          years={years}
          strand={{ index, count: guild.strands.length }}
          onPoint={(column) =>
            nerve.flash(drawnColumn(guild.sessions.length, column), index)
          }
        />
      )}
      {named && (
        <SubjectAside
          slug={slug}
          tags={tags}
          content={failed ? null : { people, resources }}
          openDoors={openDoors}
        />
      )}
    </>
  );
}

function Subject({
  slug,
  guild,
  index,
  strand,
}: Readonly<{
  slug: string;
  guild: GuildStrands;
  index: number;
  strand: Strand;
}>) {
  const content = useSubjectContent(slug, guild, index);
  useCommunityCrumbs([{ label: strand.name }]);
  useGuildNerve(
    slug,
    useMemo(() => ({ kind: "strand" as const, strand: index }), [index]),
  );
  return (
    <article>
      <NerveVeil side="below" />
      <div className="undrawn:min-h-0 undrawn:pb-12 min-h-[38dvh] lg:min-h-[42dvh]">
        <PageHeader title={strand.name} />
        <StrandLine
          strand={strand}
          resources={content.resources.length}
          people={
            content.openDoors.data === undefined ? 0 : content.people.length
          }
        />
      </div>
      <div className="grid grid-cols-[minmax(0,1fr)] gap-x-16 gap-y-12 lg:grid-cols-[minmax(0,1.65fr)_minmax(0,1fr)]">
        <SubjectBody
          slug={slug}
          guild={guild}
          index={index}
          content={content}
        />
      </div>
    </article>
  );
}

/** One subject on its own strand: its talks through the years, its people and its resources. */
export function SubjectPage() {
  const { slug = "", subjectKey = "" } = useParams();
  const query = useStrands(slug);
  if (failedToLoad(query)) {
    return (
      <div className="flex flex-col gap-6">
        <PageHeader title="Subject" />
        <LoadFailed
          inline
          message="Could not load this subject."
          query={query}
        />
      </div>
    );
  }
  if (query.data === undefined) return null;
  const index = query.data.strands.findIndex(({ key }) => key === subjectKey);
  const strand = query.data.strands[index];
  if (strand === undefined) {
    return <NotFoundPage homeTo={`/communities/${slug}/expertise`} />;
  }
  return (
    <Subject slug={slug} guild={query.data} index={index} strand={strand} />
  );
}
