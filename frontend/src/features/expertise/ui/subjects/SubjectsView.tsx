import { useMemo, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";

import type { Room } from "@/components/nerve/camera";
import {
  useDrawable,
  useNerveMovesWithPage,
} from "@/components/nerve/use-nerve";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageGoesOn } from "@/components/patterns/PageGoesOn";
import { PageHeader } from "@/components/patterns/PageHeader";
import { useOpenDoors } from "@/features/expertise/api/use-open-doors";
import { OpenDoorsShelf } from "@/features/expertise/ui/OpenDoorsShelf";
import { NameSubjects } from "@/features/expertise/ui/subjects/NameSubjects";
import { sessionsSoFar } from "@/features/expertise/ui/subjects/subject-words";
import { SubjectNames } from "@/features/expertise/ui/subjects/SubjectNames";
import { useGuildNerve } from "@/features/strands/api/use-guild-nerve";
import { useStrands } from "@/features/strands/api/use-strands";
import type { GuildStrands } from "@/features/strands/domain/strands";
import { namedSubjectCount } from "@/features/strands/domain/subjects";
import { cn } from "@/lib/cn";
import { failedToLoad } from "@/lib/failed-to-load";
import { plural } from "@/lib/plural";

/** The column every other page about the subjects stands in. */
const FRAME = "mx-auto w-full max-w-[75rem]";

const WHOLE = { kind: "whole" } as const;

const headline = (guild: GuildStrands) =>
  `${plural(namedSubjectCount(guild.strands), "subject")}, ${sessionsSoFar(guild)}`;

function NoSubjects() {
  return (
    <div className="undrawn:min-h-0 mx-auto flex min-h-[60dvh] w-full max-w-[75rem] flex-col gap-3">
      <PageHeader title="No subjects yet" />
      <p className="text-muted-foreground max-w-[48ch] text-lg">
        A subject appears with the first session that has a tagged talk.
      </p>
    </div>
  );
}

function SubjectStage({
  slug,
  guild,
  onPoint,
  onRoom,
}: Readonly<{
  slug: string;
  guild: GuildStrands;
  onPoint: (strand: number | null) => void;
  onRoom: (room: Room | null) => void;
}>) {
  const drawable = useDrawable();
  return (
    <div className="undrawn:min-h-0 flex min-h-[calc(100dvh-17rem)] flex-col">
      <div className={FRAME}>
        <PageHeader title={headline(guild)} />
        <p className="text-muted-foreground mt-3 mb-4 hidden text-lg md:block">
          {drawable
            ? "Thick while talked about, thin when quiet."
            : "Each subject with its number of talks, or the month it went quiet."}
        </p>
      </div>
      <SubjectNames
        slug={slug}
        strands={guild.strands}
        onPoint={onPoint}
        onRoom={onRoom}
      />
    </div>
  );
}

/** What waits below the strands, in the words of the button that leads there. */
function useWayDown(slug: string): string {
  const { data = [] } = useOpenDoors(slug);
  const people = new Set(
    data.flatMap((area) => area.people.map(({ userId }) => userId)),
  );
  if (people.size === 0) return "More";
  return people.size === 1
    ? "1 person takes questions"
    : `${people.size} people take questions`;
}

/** The whole nerve with a name on every strand, and below it who takes questions. */
export function SubjectsView() {
  const { slug = "" } = useParams();
  const navigate = useNavigate();
  const [pointed, setPointed] = useState<number | null>(null);
  const query = useStrands(slug);
  const [room, setRoom] = useState<Room | null>(null);
  const view = useMemo(
    () => (room === null ? WHOLE : { ...WHOLE, room }),
    [room],
  );
  const wayDown = useWayDown(slug);
  useGuildNerve(slug, view, pointed);
  useNerveMovesWithPage();

  if (failedToLoad(query)) {
    return (
      <div className={cn(FRAME, "flex flex-col gap-6")}>
        <PageHeader title="Subjects" />
        <LoadFailed
          inline
          message="Could not load the subjects."
          query={query}
        />
      </div>
    );
  }
  if (query.data === undefined)
    return <PageHeader title="Subjects" className={FRAME} />;
  const guild = query.data;
  const empty = guild.sessions.length === 0 || guild.strands.length === 0;

  function askWhoKnows(tag: string) {
    const search = new URLSearchParams({
      view: "search",
      term: tag,
      who: "open",
    });
    void navigate(`/communities/${slug}/expertise?${search.toString()}`);
  }

  return (
    <PageGoesOn
      label={wayDown}
      cue={wayDown}
      first={
        empty ? (
          <NoSubjects />
        ) : (
          <SubjectStage
            slug={slug}
            guild={guild}
            onPoint={setPointed}
            onRoom={setRoom}
          />
        )
      }
    >
      <div className={cn(FRAME, "flex flex-col gap-10 pt-6")}>
        <OpenDoorsShelf slug={slug} onOpen={askWhoKnows} />
        {!guild.named && !empty && <NameSubjects slug={slug} />}
      </div>
    </PageGoesOn>
  );
}
