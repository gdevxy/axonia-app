import { runSheet, sectionAnchorId } from "@/features/events/domain/run-sheet";
import { type Section, sectionLabel } from "@/features/events/domain/section";
import type { Session } from "@/features/events/domain/session";
import { FEEDBACK_ANCHOR_ID } from "@/features/events/domain/session-feedback";
import type { SessionPhase } from "@/features/events/domain/session-phase";
import { SectionTypeIcon } from "@/features/events/ui/section-type-visual";
import { cn } from "@/lib/cn";

/** Below this, the page is short enough to need no map. */
export const RAIL_MIN_SECTIONS = 4;

interface Stop {
  id: string;
  label: string;
  minutes?: number;
  section?: Section;
}

function stopsOf(
  session: Session,
  phase: SessionPhase,
  feedbackShows: boolean,
): Stop[] {
  const sections = runSheet(session).rows.map(({ section, runMinutes }) => ({
    id: sectionAnchorId(section.id),
    label: sectionLabel(section),
    minutes: runMinutes,
    section,
  }));
  if (phase !== "held") return sections;
  return [
    ...sections,
    ...(feedbackShows ? [{ id: FEEDBACK_ANCHOR_ID, label: "Feedback" }] : []),
    { id: "session-outcomes", label: "Action points" },
    { id: "session-resources", label: "Resources" },
  ];
}

/**
 * The whole session named in one line that stays at the top while a reader scrolls through it.
 *
 * Plain anchors rather than `NavLink`: a router link decides its own active state from the path
 * and drops an `aria-current` passed in from outside, which is wrong for a map of one page.
 */
export function SessionRail({
  session,
  phase,
  activeId,
  feedbackShows = false,
}: Readonly<{
  session: Session;
  phase: SessionPhase;
  /** The anchor the reader is inside, from the page's scroll spy. */
  activeId: string | null;
  /** Whether the session's feedback part has anything for this reader. */
  feedbackShows?: boolean;
}>) {
  return (
    <nav
      aria-label="This session"
      className="border-border bg-background/90 sticky top-2 z-20 max-w-full [scrollbar-width:none] self-start overflow-x-auto rounded-full border p-1 backdrop-blur-lg"
    >
      <ul className="flex w-max gap-1">
        {stopsOf(session, phase, feedbackShows).map(
          ({ id, label, minutes, section }) => (
            <li key={id}>
              <a
                href={`#${id}`}
                {...(id === activeId
                  ? { "aria-current": "location" as const }
                  : {})}
                className={cn(
                  "focus-visible:ring-focus-ring inline-flex min-h-11 items-center gap-2 rounded-full py-1 pr-4 pl-2 text-sm font-semibold whitespace-nowrap outline-none focus-visible:ring-2 sm:min-h-10",
                  section === undefined && "pl-4",
                  id === activeId
                    ? "bg-surface-sunken text-foreground"
                    : "text-muted-foreground hover:text-foreground",
                )}
              >
                {section && (
                  <SectionTypeIcon
                    typeId={section.sectionTypeId ?? section.id}
                    label={label}
                    icon={section.sectionTypeIcon}
                    accentColor={section.sectionTypeAccentColor}
                    size={14}
                    className="rounded-full"
                  />
                )}
                {label}
                {minutes !== undefined && (
                  <span className="font-medium tabular-nums opacity-80">
                    {minutes} min
                  </span>
                )}
              </a>
            </li>
          ),
        )}
      </ul>
    </nav>
  );
}
