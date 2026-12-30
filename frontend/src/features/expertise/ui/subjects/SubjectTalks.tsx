import { Link } from "react-router-dom";

import type {
  SubjectSession,
  SubjectYear,
} from "@/features/expertise/domain/subject-content";
import { StrandMark } from "@/features/strands/ui/StrandMark";
import { dayInZone } from "@/lib/day-in-zone";
import { plural } from "@/lib/plural";

const NAMES = new Intl.ListFormat("en-GB", { type: "conjunction" });

/** What stands under the day of a session that is not one held. */
const STATE = {
  HELD: null,
  AWAITING: "Not closed yet",
  PLANNED: "Planned",
} as const satisfies Record<SubjectSession["state"], string | null>;

const dayOf = ({ at, zone }: SubjectSession) =>
  dayInZone(at, zone, "en-GB", { day: "numeric", month: "long" });

/** What the session is called here: by its own title only where no talk of it can be named. */
function unnamed(session: SubjectSession): string | null {
  const missing = session.count - session.talks.length;
  if (missing <= 0) return null;
  if (session.talks.length > 0) return `${plural(missing, "more talk")}`;
  return session.title ?? plural(missing, "talk");
}

function SessionRow({
  slug,
  session,
  strand,
  onPoint,
}: Readonly<{
  slug: string;
  session: SubjectSession;
  strand: { index: number; count: number };
  onPoint: (column: number) => void;
}>) {
  const rest = unnamed(session);
  return (
    <li className="border-border border-t">
      <Link
        to={`/communities/${slug}/sessions/${session.id}`}
        onPointerEnter={() => onPoint(session.column)}
        onFocus={() => onPoint(session.column)}
        className="group focus-visible:ring-focus-ring flex gap-4 rounded-md py-4 outline-none focus-visible:ring-2"
      >
        <StrandMark strand={strand} />
        <span className="flex min-w-0 flex-1 flex-col gap-2">
          {session.talks.map((talk) => (
            <span key={talk.id} className="flex flex-col">
              <span className="text-foreground group-hover:text-primary-ink text-lg font-semibold tracking-[-0.012em] text-pretty">
                {talk.title}
              </span>
              {talk.speakers.length > 0 && (
                <span className="text-muted-foreground text-base">
                  {NAMES.format(talk.speakers)}
                </span>
              )}
            </span>
          ))}
          {rest !== null && (
            <span
              className={
                session.talks.length > 0
                  ? "text-muted-foreground text-base"
                  : "text-foreground group-hover:text-primary-ink text-lg font-semibold tracking-[-0.012em] text-pretty"
              }
            >
              {rest}
            </span>
          )}
        </span>
        <span className="text-muted-foreground shrink-0 pt-0.5 text-right text-sm">
          {dayOf(session)}
          {STATE[session.state] !== null && (
            <span className="block">{STATE[session.state]}</span>
          )}
        </span>
      </Link>
    </li>
  );
}

export function SubjectTalks({
  slug,
  years,
  strand,
  onPoint,
}: Readonly<{
  slug: string;
  years: readonly SubjectYear[];
  strand: { index: number; count: number };
  onPoint: (column: number) => void;
}>) {
  if (years.length === 0) {
    return (
      <p className="text-muted-foreground text-lg">
        No talk about this subject yet.
      </p>
    );
  }
  return (
    <div className="flex flex-col gap-10">
      {years.map(({ year, sessions }) => (
        <section key={year} aria-label={year}>
          <h2 className="font-display mb-3 text-3xl font-semibold tracking-[-0.03em] tabular-nums">
            {year}
          </h2>
          <ul className="border-border border-b">
            {sessions.map((session) => (
              <SessionRow
                key={session.id}
                slug={slug}
                session={session}
                strand={strand}
                onPoint={onPoint}
              />
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}
