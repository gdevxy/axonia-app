import { useMemo, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";

import type { Room } from "@/components/nerve/camera";
import {
  useDrawable,
  useNerveMovesWithPage,
} from "@/components/nerve/use-nerve";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { OpenDoorsShelf } from "@/features/expertise/ui/OpenDoorsShelf";
import { NameSubjects } from "@/features/expertise/ui/subjects/NameSubjects";
import { sessionsSoFar } from "@/features/expertise/ui/subjects/subject-words";
import { SubjectNames } from "@/features/expertise/ui/subjects/SubjectNames";
import { useGuildNerve } from "@/features/strands/api/use-guild-nerve";
import { useStrands } from "@/features/strands/api/use-strands";
import type { GuildStrands } from "@/features/strands/domain/strands";
import { namedSubjectCount } from "@/features/strands/domain/subjects";
import { failedToLoad } from "@/lib/failed-to-load";
import { plural } from "@/lib/plural";

const WHOLE = { kind: "whole" } as const;

const headline = (guild: GuildStrands) =>
  `${plural(namedSubjectCount(guild.strands), "subject")}, ${sessionsSoFar(guild)}`;

function NoSubjects() {
  return (
    <div className="undrawn:min-h-0 flex min-h-[60dvh] flex-col gap-3">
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
    <div className="undrawn:min-h-0 flex min-h-[calc(100dvh-14rem)] flex-col lg:min-h-[calc(100dvh-13rem)]">
      <PageHeader title={headline(guild)} />
      <p className="text-muted-foreground mt-3 mb-4 hidden max-w-[52ch] text-lg md:block">
        {drawable
          ? "A strand swells while its subject is talked about and thins when it goes quiet."
          : "Each subject with its number of talks, or the month it went quiet."}
      </p>
      <SubjectNames
        slug={slug}
        strands={guild.strands}
        onPoint={onPoint}
        onRoom={onRoom}
      />
    </div>
  );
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
  useGuildNerve(slug, view, pointed);
  useNerveMovesWithPage();

  if (failedToLoad(query)) {
    return (
      <div className="flex flex-col gap-6">
        <PageHeader title="Subjects" />
        <LoadFailed
          inline
          message="Could not load the subjects."
          query={query}
        />
      </div>
    );
  }
  if (query.data === undefined) return <PageHeader title="Subjects" />;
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
    <div className="flex flex-col gap-10">
      {empty ? (
        <NoSubjects />
      ) : (
        <SubjectStage
          slug={slug}
          guild={guild}
          onPoint={setPointed}
          onRoom={setRoom}
        />
      )}
      <div className="flex w-full max-w-5xl flex-col gap-10">
        <OpenDoorsShelf slug={slug} onOpen={askWhoKnows} />
        {!guild.named && !empty && <NameSubjects slug={slug} />}
      </div>
    </div>
  );
}
