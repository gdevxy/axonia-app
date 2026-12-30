import { useState } from "react";
import { Link, useParams } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { buttonClass } from "@/components/ui/Button";
import { SearchField } from "@/components/ui/SearchField";
import { SegmentedControl } from "@/components/ui/SegmentedControl";
import { Skeleton } from "@/components/ui/Skeleton";
import { useGuildPeople } from "@/features/community/api/use-guild-people";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import {
  type GuildPerson,
  newFaces,
  type PeopleSegment,
  searchPeople,
} from "@/features/community/domain/people";
import { useCommunityCrumbs } from "@/features/community/ui/community-chrome";
import { InvitePeople } from "@/features/community/ui/people/InvitePeople";
import { Register } from "@/features/community/ui/people/Register";
import type { Strand } from "@/features/strands/domain/strands";
import { failedToLoad } from "@/lib/failed-to-load";
import { plural } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";

const NEW_FOR_DAYS = 30;
const DAY_MS = 86_400_000;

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
    <div aria-hidden className="mt-12 grid gap-3 lg:pl-92">
      {Array.from({ length: 6 }, (_, index) => (
        <Skeleton key={index} className="h-23 rounded-[2.75rem]" />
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
      <div className="mt-8">
        <h2 className="sr-only">Everyone by name</h2>
        <Register
          slug={slug}
          people={found}
          strands={strands}
          lately={lately}
        />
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
