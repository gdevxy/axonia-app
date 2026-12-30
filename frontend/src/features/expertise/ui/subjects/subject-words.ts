import {
  type GuildStrands,
  isQuiet,
  type Strand,
} from "@/features/strands/domain/strands";
import { plural } from "@/lib/plural";

function monthOf(iso: string, now: Date): string {
  const date = new Date(iso);
  return date.toLocaleDateString("en-GB", {
    month: "long",
    ...(date.getFullYear() === now.getFullYear() ? {} : { year: "numeric" }),
  });
}

/** The ground words keep under them where they lie on a strand: any thinner and its light takes them below AA. */
export const ON_STRAND = "bg-background/90 rounded-2xl px-2.5 py-0.5";

/** What stands beside a subject's name: how much it was talked about, or since when it is quiet. */
export function subjectState(strand: Strand, now: Date): string {
  if (strand.talks === 0) return "no talk held yet";
  if (strand.lastAt !== null && isQuiet(strand, now))
    return `quiet since ${monthOf(strand.lastAt, now)}`;
  return plural(strand.talks, "talk");
}

/** How many sessions a guild held, and how many past ones nobody has closed yet, which may count or not. */
export function sessionsSoFar({
  sessions,
}: Pick<GuildStrands, "sessions">): string {
  const count = (state: GuildStrands["sessions"][number]["state"]) =>
    sessions.filter((session) => session.state === state).length;
  const held = count("HELD");
  const open = count("AWAITING");
  if (open === 0)
    return held === 0
      ? "no session held yet"
      : `${plural(held, "session")} held`;
  return held === 0
    ? `${plural(open, "session")} not closed yet`
    : `${plural(held, "session")} held, ${open} not closed yet`;
}
