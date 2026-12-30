import { useState } from "react";
import { Link, useParams } from "react-router-dom";

import { currentUserId } from "@/auth/current-user";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { buttonClass } from "@/components/ui/Button";
import { SearchField } from "@/components/ui/SearchField";
import { SegmentedControl } from "@/components/ui/SegmentedControl";
import { Skeleton } from "@/components/ui/Skeleton";
import { useGuildPeople } from "@/features/community/api/use-guild-people";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import {
  byLetter,
  type GuildPerson,
  newFaces,
  type PeopleSegment,
  searchPeople,
} from "@/features/community/domain/people";
import { useCommunityCrumbs } from "@/features/community/ui/community-chrome";
import { InvitePeople } from "@/features/community/ui/people/InvitePeople";
import { NewFaces } from "@/features/community/ui/people/NewFaces";
import { PersonEntry } from "@/features/community/ui/people/PersonEntry";
import type { Strand } from "@/features/strands/domain/strands";
import { cn } from "@/lib/cn";
import { failedToLoad } from "@/lib/failed-to-load";
import { plural } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";

const NEW_FOR_DAYS = 30;
const DAY_MS = 86_400_000;

/** Up to here the letters flow down columns side by side; past it a column would outlast the window by far. */
const SIDE_BY_SIDE = 40;

function useJoinedLately(
  people: readonly GuildPerson[],
): readonly GuildPerson[] {
  const now = useNow();
  return newFaces(
    people,
    new Date(now.getTime() - NEW_FOR_DAYS * DAY_MS).toISOString(),
  );
}

function openOnes(people: readonly GuildPerson[]): readonly GuildPerson[] {
  return people.filter(({ openOn }) => openOn.length > 0);
}

function factsOf(open: number, lately: number): string {
  return [
    ...(open > 0 ? [`${plural(open, "person")} to ask`] : []),
    ...(lately > 0 ? [`${plural(lately, "new face")} this month`] : []),
  ].join(", ");
}

function PeopleOnTheirWay() {
  return (
    <div
      aria-hidden
      className="mt-12 grid grid-cols-1 gap-x-12 gap-y-7 md:grid-cols-2 xl:grid-cols-3"
    >
      {Array.from({ length: 9 }, (_, index) => (
        <div key={index} className="flex items-center gap-4">
          <Skeleton className="size-12 rounded-full" />
          <div className="flex flex-1 flex-col gap-2">
            <Skeleton className="h-4 w-1/2" />
            <Skeleton className="h-4 w-3/4" />
          </div>
        </div>
      ))}
    </div>
  );
}

function Register({
  slug,
  people,
  strands,
}: Readonly<{
  slug: string;
  people: readonly GuildPerson[];
  strands: readonly Strand[];
}>) {
  const me = currentUserId();
  if (people.length === 0) {
    return (
      <p className="text-muted-foreground mt-10 text-lg">
        Nobody matches this search.
      </p>
    );
  }
  const flowing = people.length <= SIDE_BY_SIDE;
  return (
    <div
      className={cn("mt-6", flowing && "gap-x-10 md:columns-2 xl:columns-3")}
    >
      {byLetter(people).map(({ letter, people: held }) => (
        <section
          key={letter}
          aria-label={letter}
          className={cn(
            "border-border grid border-t py-3",
            flowing
              ? "break-inside-avoid grid-cols-[2.25rem_minmax(0,1fr)]"
              : "grid-cols-1 gap-x-10 md:grid-cols-[3rem_minmax(0,1fr)]",
          )}
        >
          <h3 className="font-display text-muted-foreground pt-3 text-2xl font-semibold">
            {letter}
          </h3>
          <ul
            className={cn(
              "grid min-w-0 gap-x-12",
              !flowing && "grid-cols-1 md:grid-cols-2 xl:grid-cols-3",
            )}
          >
            {held.map((person) => (
              <PersonEntry
                key={person.userId}
                slug={slug}
                person={person}
                strands={strands}
                isMe={person.userId === me}
              />
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}

function Directory({
  slug,
  people,
  joinedLately,
  strands,
}: Readonly<{
  slug: string;
  people: readonly GuildPerson[];
  joinedLately: readonly GuildPerson[];
  strands: readonly Strand[];
}>) {
  const [query, setQuery] = useState("");
  const [segment, setSegment] = useState<PeopleSegment>("everyone");
  const lately = new Set(joinedLately);
  const open = openOnes(people);
  const segments: Record<PeopleSegment, readonly GuildPerson[]> = {
    everyone: people,
    open,
    new: people.filter((person) => lately.has(person)),
  };
  const found = searchPeople(
    segments[segment],
    query,
    strands.map(({ name }) => name),
  );
  const untouched = query.trim() === "" && segment === "everyone";
  // Where everybody is new, the register below already shows them all.
  const showsNewFaces =
    untouched && joinedLately.length > 0 && joinedLately.length < people.length;
  return (
    <>
      <div className="mt-8 flex flex-wrap items-center gap-3">
        <SearchField
          label="Search people"
          placeholder="Name, team or subject"
          value={query}
          onChange={setQuery}
          className="min-w-56 flex-1 sm:max-w-sm"
        />
        <SegmentedControl
          label="Show"
          hideLabel
          value={segment}
          onChange={(value) => setSegment(value as PeopleSegment)}
          options={[
            { id: "everyone", label: "Everyone" },
            { id: "open", label: "To ask", count: open.length },
            { id: "new", label: "New", count: joinedLately.length },
          ]}
        />
      </div>
      {showsNewFaces && <NewFaces people={joinedLately} />}
      <div className={showsNewFaces ? "mt-12" : "mt-8"}>
        <h2 className="sr-only">Everyone by name</h2>
        <Register slug={slug} people={found} strands={strands} />
      </div>
    </>
  );
}

function PeopleActions({ slug }: Readonly<{ slug: string }>) {
  const access = useManagementAccess(slug);
  return (
    <div className="flex flex-wrap gap-3">
      {access.members && (
        <Link
          to={`/communities/${slug}/settings/members`}
          className={buttonClass("outline")}
        >
          Members and roles
        </Link>
      )}
      <InvitePeople slug={slug} />
    </div>
  );
}

/** Everyone in the community by name: what they spoke about, who takes questions and who is new. */
export function PeoplePage() {
  const { slug = "" } = useParams();
  const { people, strands, roster, names } = useGuildPeople(slug);
  const failed = [roster, names].find(failedToLoad);
  const joinedLately = useJoinedLately(people ?? []);
  const facts = factsOf(openOnes(people ?? []).length, joinedLately.length);
  useCommunityCrumbs([]);
  return (
    <section>
      <PageHeader
        title={
          people === undefined ? "People" : plural(people.length, "person")
        }
        {...(facts === "" ? {} : { description: facts })}
        action={<PeopleActions slug={slug} />}
      />
      {failed !== undefined && (
        <div className="mt-8">
          <LoadFailed
            inline
            message="Could not load the people here."
            query={failed}
          />
        </div>
      )}
      {failed === undefined && people === undefined && <PeopleOnTheirWay />}
      {people !== undefined && (
        <Directory
          slug={slug}
          people={people}
          joinedLately={joinedLately}
          strands={strands}
        />
      )}
    </section>
  );
}
