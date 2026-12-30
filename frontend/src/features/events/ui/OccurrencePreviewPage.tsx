import { Link, useNavigate } from "react-router-dom";

import { EmptyState } from "@/components/patterns/EmptyState";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Button, buttonClass } from "@/components/ui/Button";
import { useIsOrganizer } from "@/features/community/api/use-organizer";
import { useCommunityCrumbs } from "@/features/community/ui/community-chrome";
import { useOpenOccurrence } from "@/features/events/api/use-open-occurrence";
import { useSchedule } from "@/features/events/api/use-schedule";
import { useSkipOccurrence } from "@/features/events/api/use-sessions";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { hasPassed } from "@/features/events/domain/schedule";
import { addDaysIso } from "@/features/events/domain/schedule-window";
import { ProjectedNotice } from "@/features/events/ui/ProjectedNotice";
import { occurrenceWhen } from "@/features/events/ui/session-when";
import { failedToLoad, stillLoading } from "@/lib/failed-to-load";

function sectionHeading(section: ScheduleEntry["sections"][number]): string {
  const sectionType = section.sectionType ?? "Section";
  return section.title ? `${sectionType}: ${section.title}` : sectionType;
}

/**
 * Skipping is for calling an occurrence off in advance. The server refuses a retroactive one
 * outright (`OCCURRENCE_IN_PAST`), and this page surfaces no refusal at all, so past the hour the
 * button read as live and answered by doing nothing.
 */
function skippable(entry: ScheduleEntry, canManage: boolean): boolean {
  return canManage && !hasPassed(entry);
}

interface Props {
  slug: string;
  seriesId: number;
  date: string;
}

/**
 * A read-only preview of a projected (virtual) occurrence. Viewing never
 * materializes a row — only the explicit "Open for sign-up" action does, after
 * which the member is redirected to the now-real session page.
 */
export function OccurrencePreviewPage({
  slug,
  seriesId,
  date,
}: Readonly<Props>) {
  const fromIso = `${date}T00:00:00.000Z`;
  const toIso = addDaysIso(fromIso, 1);
  const scheduleQuery = useSchedule(slug, fromIso, toIso);
  const { open, isPending } = useOpenOccurrence(slug);
  const navigate = useNavigate();
  const canManage = useIsOrganizer(slug);
  const skip = useSkipOccurrence(slug);

  const entry =
    (scheduleQuery.data ?? []).find(
      (e) => e.virtual && e.seriesId === seriesId && e.occurrenceDate === date,
    ) ?? null;
  const label = entry?.displayTitle ?? "Session";
  useCommunityCrumbs([{ label }]);

  if (failedToLoad(scheduleQuery)) {
    return (
      <LoadFailed message="Could not load this session" query={scheduleQuery} />
    );
  }
  if (stillLoading(scheduleQuery)) {
    return <p className="text-muted-foreground text-base">Loading…</p>;
  }
  if (!entry) {
    return (
      <EmptyState
        title="This date is no longer on the schedule"
        action={
          <Link
            to={`/communities/${slug}/schedule`}
            className={buttonClass("secondary")}
          >
            All sessions
          </Link>
        }
      />
    );
  }

  return (
    <section className="flex flex-col gap-10">
      <header className="flex flex-col gap-5">
        <h1 className="font-display text-foreground max-w-[20ch] text-4xl leading-[1.04] font-semibold tracking-[-0.04em] text-balance break-words md:text-6xl">
          {label}
        </h1>
        <p className="text-muted-foreground text-base md:text-lg">
          {occurrenceWhen(entry)}
        </p>
        <ProjectedNotice className="text-base" />
        <div className="flex flex-wrap items-center gap-2">
          <Button isDisabled={isPending} onPress={() => open(seriesId, date)}>
            Open for sign-up
          </Button>
          {skippable(entry, canManage) && (
            <Button
              variant="ghost"
              isDisabled={skip.isPending}
              onPress={() =>
                skip.mutate(
                  { seriesId, occurrenceDate: date },
                  {
                    onSuccess: () =>
                      void navigate(`/communities/${slug}/schedule`),
                  },
                )
              }
            >
              Skip
            </Button>
          )}
        </div>
      </header>
      <ul className="flex max-w-2xl flex-col">
        {entry.sections.map((section, idx) => (
          <li
            key={section.id ?? idx}
            className="border-border flex flex-wrap items-baseline justify-between gap-x-4 border-t py-4"
          >
            <h2 className="font-display text-foreground min-w-0 text-xl font-semibold tracking-[-0.02em] break-words">
              {sectionHeading(section)}
            </h2>
            {section.durationMinutes !== null && (
              <span className="text-muted-foreground text-sm tabular-nums">
                {section.durationMinutes} min
              </span>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
