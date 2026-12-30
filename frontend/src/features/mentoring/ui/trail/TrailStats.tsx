import type { ReactNode } from "react";

import type { Journal } from "@/features/mentoring/domain/mentoring";
import {
  meetingCount,
  notesBy,
  ROLE_INK,
} from "@/features/mentoring/ui/journal-people";
import { upcomingOf } from "@/features/mentoring/ui/logbook/plan";
import {
  dayOfMonth,
  monthOf,
  weekdayOf,
} from "@/features/mentoring/ui/meeting-day";

function Stat({
  value,
  label,
  children,
}: Readonly<{ value: string; label: string; children?: ReactNode }>) {
  return (
    <li className="flex min-w-0 flex-col sm:min-w-28">
      <span className="font-display text-foreground text-3xl leading-none font-semibold tracking-[-0.03em] tabular-nums">
        {value}
      </span>{" "}
      <span className="text-muted-foreground mt-1.5 text-sm">{label}</span>
      {children}
    </li>
  );
}

/** Both people's share of the notes as two colours, never as a count per person. */
function SplitBar({ journal }: Readonly<{ journal: Journal }>) {
  const mentor = notesBy(journal, "MENTOR").length;
  const total = journal.notes.length;
  return (
    <span
      aria-hidden
      data-testid="notes-split"
      className="mt-2 flex h-2 w-full overflow-hidden rounded-full"
    >
      <span
        style={{
          width: `${(mentor / total) * 100}%`,
          background: ROLE_INK.MENTOR,
        }}
      />
      <span className="flex-1" style={{ background: ROLE_INK.MENTEE }} />
    </span>
  );
}

function NextMeeting({ journal }: Readonly<{ journal: Journal }>) {
  const [next] = journal.meetings;
  if (next === undefined) return null;
  const upcomingLater = upcomingOf(journal).length - (next.passed ? 0 : 1);
  return (
    <li className="col-span-2 flex items-center gap-3 sm:ml-auto">
      <span
        aria-hidden
        className="bg-surface w-12 shrink-0 overflow-hidden rounded-sm text-center shadow-[0_1px_0_var(--border-strong)]"
      >
        <span className="bg-warning text-warning-foreground block text-xs leading-[18px] font-semibold">
          {monthOf(next.on)}
        </span>
        <span className="font-display text-foreground block text-xl leading-[26px] font-semibold">
          {dayOfMonth(next.on)}
        </span>
      </span>
      <span className="flex flex-col">
        <span className="text-foreground font-semibold">
          {next.passed ? "Last meeting" : "Next meeting"}
        </span>
        <span className="text-muted-foreground text-sm">
          {weekdayOf(next.on)} {dayOfMonth(next.on)} {monthOf(next.on)}
          {next.passed && " · passed"}
          {upcomingLater > 0 && ` · ${upcomingLater} more planned`}
        </span>
      </span>
    </li>
  );
}

function linksShared(journal: Journal): number {
  const onTopics = journal.topics.reduce(
    (sum, topic) => sum + topic.pointers.length,
    0,
  );
  const onNotes = journal.notes.reduce(
    (sum, note) => sum + note.pointers.length,
    0,
  );
  return onTopics + onNotes;
}

/** What the trail adds up to: topics reached, meetings, notes, links and the next meeting. */
export function TrailStats({ journal }: Readonly<{ journal: Journal }>) {
  const done = journal.topics.filter((topic) => topic.state === "DONE").length;
  const meetings = meetingCount(journal);
  const notes = journal.notes.length;
  const links = linksShared(journal);
  return (
    <ul
      aria-label="The pairing so far"
      className="border-border grid grid-cols-2 gap-x-10 gap-y-6 border-t pt-6 sm:flex sm:flex-wrap"
    >
      <Stat
        value={`${done} of ${journal.topics.length}`}
        label="topics reached"
      />
      <Stat
        value={String(meetings)}
        label={meetings === 1 ? "meeting" : "meetings"}
      />
      <Stat value={String(notes)} label={notes === 1 ? "note" : "notes"}>
        {notes > 0 && <SplitBar journal={journal} />}
      </Stat>
      <Stat
        value={String(links)}
        label={links === 1 ? "link shared" : "links shared"}
      />
      <NextMeeting journal={journal} />
    </ul>
  );
}
