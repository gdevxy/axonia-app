import { Link } from "react-router-dom";

import { strandColor } from "@/components/nerve/spectrum";
import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import type { GuildPerson } from "@/features/community/domain/people";
import { MemberLabel } from "@/features/identity/ui/MemberLabel";
import type { Strand } from "@/features/strands/domain/strands";
import { subjectPath } from "@/features/strands/domain/subjects";
import { userHue } from "@/lib/user-hue";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

const SHOWN_SUBJECTS = 3;
const SHOWN_AREAS = 3;

const LINK =
  "hover:text-foreground focus-visible:ring-focus-ring rounded-sm underline-offset-4 outline-none hover:underline focus-visible:ring-2";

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
  const dark = useIsDarkTheme();
  const named = subjects.flatMap((index) => {
    const strand = strands[index];
    return strand === undefined ? [] : [{ index, ...strand }];
  });
  if (named.length === 0) return null;
  const more = named.length - SHOWN_SUBJECTS;
  return (
    <ul
      aria-label="Spoke about"
      className="text-muted-foreground mt-1.5 flex flex-wrap gap-x-3.5 gap-y-1 text-sm"
    >
      {named.slice(0, SHOWN_SUBJECTS).map(({ index, key, name }) => (
        <li key={key} className="flex min-w-0 items-center gap-1.5">
          <span
            aria-hidden
            style={{ background: strandColor(index, strands.length, dark) }}
            className="h-3.5 w-0.75 shrink-0 rounded-full"
          />
          <Link to={subjectPath(slug, key)} className={LINK}>
            {name}
          </Link>
        </li>
      ))}
      {more > 0 && <li>{more} more</li>}
    </ul>
  );
}

function OpenOn({
  slug,
  areas,
}: Readonly<{ slug: string; areas: readonly string[] }>) {
  if (areas.length === 0) return null;
  const more = areas.length - SHOWN_AREAS;
  return (
    <p className="text-muted-foreground mt-1.5 text-sm">
      <span className="text-foreground font-medium">Takes questions on</span>{" "}
      {areas.slice(0, SHOWN_AREAS).map((tag, index) => (
        <span key={tag}>
          {index > 0 && ", "}
          <Link to={searchPath(slug, tag)} className={LINK}>
            {tag}
          </Link>
        </span>
      ))}
      {more > 0 && ` and ${more} more`}
    </p>
  );
}

/** One person: who they are, what they spoke about and what they can be asked. */
export function PersonEntry({
  slug,
  person,
  strands,
  isMe,
}: Readonly<{
  slug: string;
  person: GuildPerson;
  strands: readonly Strand[];
  isMe: boolean;
}>) {
  const { userId, name, status, avatarUrl, role, unit, openOn } = person;
  const standing = [
    ...(isMe ? ["Me"] : []),
    ...(role === "ORGANIZER" ? ["Organizer"] : []),
    ...(unit === "" ? [] : [unit]),
  ].join(", ");
  return (
    <li className="flex min-w-0 items-start gap-4 py-3.5">
      <MemberAvatar
        name={name}
        hue={userHue(userId)}
        subject={userId}
        src={avatarUrl}
        className="size-12 text-base"
        open={openOn.length > 0}
      />
      <div className="min-w-0 pt-0.5">
        <MemberLabel
          name={name}
          status={status}
          className="text-foreground font-semibold wrap-anywhere"
        />
        {standing !== "" && (
          <p className="text-muted-foreground text-sm">{standing}</p>
        )}
        <Subjects slug={slug} subjects={person.subjects} strands={strands} />
        <OpenOn slug={slug} areas={openOn} />
      </div>
    </li>
  );
}
