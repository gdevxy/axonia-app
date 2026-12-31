import { Link } from "react-router-dom";

import { FormError } from "@/components/patterns/FormError";
import { ScrollFade } from "@/components/patterns/ScrollFade";
import { Button, buttonClass } from "@/components/ui/Button";
import { PaneHeading } from "@/features/community/ui/home/PaneHeading";
import { useEnsureOccurrence } from "@/features/events/api/use-sessions";
import { relativeDayLabel } from "@/features/events/domain/relative-day-label";
import { type ScheduleEntry, slotsOf } from "@/features/events/domain/schedule";
import { isOpen } from "@/features/events/domain/slot";
import { eventsErrorMessage } from "@/features/events/events-errors";
import { ProgrammeStops } from "@/features/events/ui/ProgrammeStops";
import {
  occurrenceHour,
  occurrenceWhen,
} from "@/features/events/ui/session-when";
import { occurrenceHref } from "@/features/events/ui/timeline/timeline";
import { useNow } from "@/lib/use-wake-at";

function whenOf(entry: ScheduleEntry, at: string, now: Date): string {
  const { label } = relativeDayLabel(now, new Date(at));
  const distance = `${label.charAt(0).toUpperCase()}${label.slice(1)}`;
  return `${distance}, ${label === "today" ? occurrenceHour(entry) : occurrenceWhen(entry)}`;
}

/** The next date of a series before anybody signed up: opened here, on the spot. */
export function ProjectedPane({
  slug,
  entry,
  at,
}: Readonly<{ slug: string; entry: ScheduleEntry; at: string }>) {
  const now = useNow();
  const ensure = useEnsureOccurrence(slug);
  const { seriesId, occurrenceDate } = entry;
  return (
    <>
      <PaneHeading when={whenOf(entry, at, now)}>
        {entry.displayTitle}
      </PaneHeading>
      <p className="text-muted-foreground mt-4 text-base">
        {slotsOf(entry).some(isOpen)
          ? "Every place is still free."
          : "No talk is planned yet."}
      </p>
      {entry.sections.length > 0 && (
        <ScrollFade label="Programme">
          <ProgrammeStops
            label="Programme"
            className="pt-3"
            stops={entry.sections.map((section) => ({
              key: section.position,
              section,
              minutes: section.durationMinutes,
            }))}
          />
        </ScrollFade>
      )}
      <div className="mt-6 flex shrink-0 flex-wrap items-center gap-2">
        {seriesId !== null && occurrenceDate !== null && (
          <Button
            isPending={ensure.isPending}
            onPress={() => ensure.mutate({ seriesId, occurrenceDate })}
          >
            Open for sign-up
          </Button>
        )}
        <Link to={occurrenceHref(entry, slug)} className={buttonClass("ghost")}>
          Look inside
        </Link>
      </div>
      <FormError
        error={ensure.error}
        message={eventsErrorMessage(ensure.error)}
      />
    </>
  );
}
