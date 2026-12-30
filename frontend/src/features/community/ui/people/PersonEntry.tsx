import { Link } from "react-router-dom";

import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import { useStrandPaint } from "@/components/woven/strand-paint";
import type { GuildPerson } from "@/features/community/domain/people";
import { personKnot } from "@/features/community/ui/people/person-knots";
import { MemberLabel } from "@/features/identity/ui/MemberLabel";
import type { Strand } from "@/features/strands/domain/strands";
import { subjectPath } from "@/features/strands/domain/subjects";
import { cn } from "@/lib/cn";
import { userHue } from "@/lib/user-hue";

const SHOWN_SUBJECTS = 3;
const SHOWN_AREAS = 3;

function searchPath(slug: string, tag: string): string {
  const search = new URLSearchParams({ view: "search", term: tag });
  return `/communities/${slug}/expertise?${search.toString()}`;
}

function Subjects({
  slug,
  subjects,
  strands,
}: Readonly<{
  slug: string;
  subjects: readonly number[];
  strands: readonly Strand[];
}>) {
  const paint = useStrandPaint();
  const named = subjects.flatMap((index) => {
    const strand = strands[index];
    return strand === undefined ? [] : [{ index, ...strand }];
  });
  if (named.length === 0) return null;
  const more = named.length - SHOWN_SUBJECTS;
  return (
    <ul
      aria-label="Spoke about"
      className="mt-1 flex flex-wrap gap-x-3.5 gap-y-1 text-sm"
    >
      {named.slice(0, SHOWN_SUBJECTS).map(({ index, key, name }) => (
        <li
          key={key}
          style={paint({ index, count: strands.length }).style}
          className="min-w-0"
        >
          <Link
            to={subjectPath(slug, key)}
            className="text-strand-ink focus-visible:ring-focus-ring rounded-sm font-medium underline-offset-4 outline-none hover:underline focus-visible:ring-2"
          >
            {name}
          </Link>
        </li>
      ))}
      {more > 0 && <li className="text-muted-foreground">{more} more</li>}
    </ul>
  );
}

function AskAbout({
  slug,
  areas,
}: Readonly<{ slug: string; areas: readonly string[] }>) {
  if (areas.length === 0) return null;
  const more = areas.length - SHOWN_AREAS;
  return (
    <div className="text-muted-foreground flex flex-wrap items-center gap-1.5 text-sm md:max-w-[50%] md:justify-end">
      <span className="mr-1">Ask about</span>
      {areas.slice(0, SHOWN_AREAS).map((tag) => (
        <Link
          key={tag}
          to={searchPath(slug, tag)}
          className="bg-surface-sunken text-foreground hover:bg-secondary hover:text-secondary-foreground focus-visible:ring-focus-ring rounded-full px-3 py-1 outline-none focus-visible:ring-2"
        >
          {tag}
        </Link>
      ))}
      {more > 0 && <span>{more} more</span>}
    </div>
  );
}

export interface PersonStanding {
  readonly isMe: boolean;
  readonly isNew: boolean;
}

/** One person: who they are, what they spoke about and what they can be asked. */
export function PersonEntry({
  slug,
  person,
  strands,
  standing: { isMe, isNew },
  isFaint,
  onPoint,
}: Readonly<{
  slug: string;
  person: GuildPerson;
  strands: readonly Strand[];
  standing: PersonStanding;
  /** Steps back while a subject this person never spoke on is pointed at. */
  isFaint: boolean;
  onPoint: (userId: string | null) => void;
}>) {
  const paint = useStrandPaint();
  const { userId, name, status, avatarUrl, role, unit, openOn } = person;
  const [first] = person.subjects;
  const facts = [
    ...(isMe ? ["Me"] : []),
    ...(role === "ORGANIZER" ? ["Organizer"] : []),
    ...(unit === "" ? [] : [unit]),
    ...(isNew ? ["New this month"] : []),
  ].join(", ");
  return (
    <li
      data-knot={personKnot(userId)}
      style={
        paint(
          first === undefined ? null : { index: first, count: strands.length },
        ).style
      }
      onPointerEnter={() => onPoint(userId)}
      onPointerLeave={() => onPoint(null)}
      className={cn(
        "woven-card woven-card-live grid min-w-0 grid-cols-[auto_minmax(0,1fr)] items-center gap-4 p-3.5 transition-opacity md:flex md:rounded-[2.75rem] md:pr-6",
        isFaint && "opacity-40",
      )}
    >
      <MemberAvatar
        name={name}
        hue={userHue(userId)}
        subject={userId}
        src={avatarUrl}
        className="size-14 text-lg md:size-16"
        open={openOn.length > 0}
      />
      <div className="min-w-0 flex-1">
        <p className="flex flex-wrap items-baseline gap-x-3">
          <MemberLabel
            name={name}
            status={status}
            className="text-foreground font-display text-lg font-semibold tracking-[-0.015em] wrap-anywhere"
          />
          {facts !== "" && (
            <span className="text-muted-foreground text-sm">{facts}</span>
          )}
        </p>
        <Subjects slug={slug} subjects={person.subjects} strands={strands} />
      </div>
      <div className="contents max-md:*:col-span-2">
        <AskAbout slug={slug} areas={openOn} />
      </div>
    </li>
  );
}
