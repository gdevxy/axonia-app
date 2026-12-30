import type { ReactNode } from "react";
import { Link } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import { Skeleton } from "@/components/ui/Skeleton";
import type { useOpenDoors } from "@/features/expertise/api/use-open-doors";
import type {
  SubjectPerson,
  SubjectResource,
} from "@/features/expertise/domain/subject-content";
import { useLearningPage } from "@/features/learning/api/use-learning";
import { failedToLoad } from "@/lib/failed-to-load";
import { plural } from "@/lib/plural";
import { userHue } from "@/lib/user-hue";

const SHOWN_RESOURCES = 10;

const LINK =
  "text-foreground hover:text-primary-ink focus-visible:ring-focus-ring decoration-border-strong rounded-sm font-medium underline underline-offset-4 outline-none focus-visible:ring-2";

function Part({
  title,
  children,
}: Readonly<{ title: string; children: ReactNode }>) {
  return (
    <section>
      <h2 className="font-display mb-3 text-2xl font-semibold tracking-[-0.025em]">
        {title}
      </h2>
      {children}
    </section>
  );
}

function searchPath(slug: string, tag: string): string {
  const search = new URLSearchParams({ view: "search", term: tag });
  return `/communities/${slug}/expertise?${search.toString()}`;
}

function personLine({ talks, takesQuestions }: SubjectPerson): string {
  return [
    ...(takesQuestions ? ["takes questions"] : []),
    ...(talks > 0 ? [plural(talks, "talk")] : []),
  ].join(", ");
}

type OpenDoors = ReturnType<typeof useOpenDoors>;

/** Speakers come with the talks, whoever takes questions on a read of its own. */
function People({
  slug,
  people,
  openDoors,
}: Readonly<{
  slug: string;
  people: readonly SubjectPerson[];
  openDoors: OpenDoors;
}>) {
  if (failedToLoad(openDoors)) {
    return (
      <div className="flex flex-col gap-4">
        {people.length > 0 && <PersonList slug={slug} people={people} />}
        <LoadFailed
          inline
          message="Could not load who takes questions."
          query={openDoors}
        />
      </div>
    );
  }
  if (people.length > 0) return <PersonList slug={slug} people={people} />;
  if (openDoors.data === undefined) {
    return (
      <div role="status" aria-label="Loading">
        <Skeleton className="h-14" />
      </div>
    );
  }
  return (
    <p className="text-muted-foreground">Nobody has spoken about it yet.</p>
  );
}

function PersonList({
  slug,
  people,
}: Readonly<{ slug: string; people: readonly SubjectPerson[] }>) {
  return (
    <ul className="flex flex-col">
      {people.map((person) => (
        <li key={person.userId}>
          <Link
            to={searchPath(slug, person.tag)}
            className="group focus-visible:ring-focus-ring flex min-h-14 items-center gap-3.5 rounded-md py-1.5 outline-none focus-visible:ring-2"
          >
            <MemberAvatar
              name={person.name}
              hue={userHue(person.userId)}
              subject={person.userId}
              src={person.avatarUrl}
              className="size-10 text-sm"
              open={person.takesQuestions}
            />
            <span className="min-w-0">
              <span className="text-foreground group-hover:text-primary-ink block truncate font-semibold">
                {person.name}
              </span>
              <span className="text-muted-foreground block text-sm">
                {personLine(person)}
              </span>
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}

function Learners({
  slug,
  tags,
}: Readonly<{ slug: string; tags: readonly string[] }>) {
  const { data } = useLearningPage(slug);
  const wanted = (data?.wanted ?? []).filter((area) => tags.includes(area.tag));
  const path = (tag: string) =>
    `/communities/${slug}/learning?area=${encodeURIComponent(tag)}`;
  const [first] = tags;
  if (data === undefined || first === undefined) return null;
  return (
    <Part title="Want to learn it">
      {wanted.length === 0 ? (
        <p className="text-muted-foreground">
          Nobody so far.{" "}
          <Link to={path(first)} className={LINK}>
            Add it to what to learn
          </Link>
        </p>
      ) : (
        <ul className="flex flex-col gap-2">
          {wanted.map(({ tag, learners }) => (
            <li key={tag}>
              <Link to={path(tag)} className={LINK}>
                {tag}
              </Link>{" "}
              <span className="text-muted-foreground">
                {plural(learners, "person")}
              </span>
            </li>
          ))}
        </ul>
      )}
    </Part>
  );
}

function Resources({
  slug,
  resources,
}: Readonly<{ slug: string; resources: readonly SubjectResource[] }>) {
  if (resources.length === 0) {
    return <p className="text-muted-foreground">Nothing captured yet.</p>;
  }
  return (
    <ul className="flex flex-col gap-3">
      {resources.slice(0, SHOWN_RESOURCES).map((resource) => (
        <li key={resource.id} className="wrap-anywhere">
          <Link
            to={`/communities/${slug}/library?q=${encodeURIComponent(resource.title)}`}
            className={LINK}
          >
            {resource.title}
          </Link>{" "}
          <span className="text-muted-foreground text-sm">
            {[resource.type, resource.contributor]
              .filter((part) => part !== null)
              .join(", ")}
          </span>
        </li>
      ))}
    </ul>
  );
}

function Tags({
  slug,
  tags,
}: Readonly<{ slug: string; tags: readonly string[] }>) {
  if (tags.length === 0) return null;
  return (
    <Part title="In the library">
      <ul className="flex flex-wrap gap-2">
        {tags.map((tag) => (
          <li key={tag}>
            <Link
              to={`/communities/${slug}/library?tag=${encodeURIComponent(tag)}`}
              className="border-border-strong hover:border-foreground focus-visible:ring-focus-ring inline-flex min-h-10 items-center rounded-full border px-4 text-sm font-medium outline-none focus-visible:ring-2"
            >
              {tag}
            </Link>
          </li>
        ))}
      </ul>
    </Part>
  );
}

/** Beside a subject's talks: who to ask, who wants to learn it, and what was captured. */
export function SubjectAside({
  slug,
  tags,
  content,
  openDoors,
}: Readonly<{
  slug: string;
  tags: readonly string[];
  /** Null when it could not be read, which the page says beside this. */
  content: Readonly<{
    people: readonly SubjectPerson[];
    resources: readonly SubjectResource[];
  }> | null;
  openDoors: OpenDoors;
}>) {
  return (
    <aside className="flex min-w-0 flex-col gap-10">
      {content !== null && (
        <Part title="Who knows about it">
          <People slug={slug} people={content.people} openDoors={openDoors} />
        </Part>
      )}
      <Learners slug={slug} tags={tags} />
      {content !== null && (
        <Part title="Resources">
          <Resources slug={slug} resources={content.resources} />
        </Part>
      )}
      <Tags slug={slug} tags={tags} />
    </aside>
  );
}
