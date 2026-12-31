import { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";

import { drawnColumn } from "@/components/nerve/nerve-data";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Button, buttonClass } from "@/components/ui/Button";
import { Skeleton } from "@/components/ui/Skeleton";
import type { Community } from "@/features/community/domain/community";
import {
  columnOfStop,
  type Stop,
  stopsOf,
} from "@/features/community/domain/time-travel";
import { GuildStage } from "@/features/community/ui/home/GuildStage";
import { PaneHeading } from "@/features/community/ui/home/PaneHeading";
import { ProjectedPane } from "@/features/community/ui/home/ProjectedPane";
import { SessionPane } from "@/features/community/ui/home/SessionPane";
import { TimeScrubber } from "@/features/community/ui/home/TimeScrubber";
import { useSessionTravel } from "@/features/community/ui/home/use-session-travel";
import { useReadySession } from "@/features/events/api/use-ready-session";
import { useSchedule } from "@/features/events/api/use-schedule";
import {
  addDaysIso,
  HORIZON_STEP_DAYS,
  startOfTodayUtc,
} from "@/features/events/domain/schedule-window";
import { useEventActions } from "@/features/events/ui/useEventActions";
import { useGuildNerve } from "@/features/strands/api/use-guild-nerve";
import { useStrands } from "@/features/strands/api/use-strands";
import type { GuildStrands } from "@/features/strands/domain/strands";
import {
  failedToLoad,
  type RetryableRead,
  stillLoading,
} from "@/lib/failed-to-load";
import { useNow } from "@/lib/use-wake-at";

/** Reads the sessions beside the one on show, so a step along the line lands on words. */
function useNeighboursReady(stops: readonly Stop[], place: number): void {
  const { prefetch } = useReadySession();
  const before = stops[place - 1]?.id ?? null;
  const after = stops[place + 1]?.id ?? null;
  useEffect(() => {
    if (before !== null) prefetch(before);
    if (after !== null) prefetch(after);
  }, [prefetch, before, after]);
}

const THE_RING = { kind: "ring" } as const;

function SessionsUnread({
  community,
  query,
}: Readonly<{ community: Community; query: RetryableRead }>) {
  useGuildNerve(community.slug, THE_RING);
  return (
    <GuildStage>
      <PaneHeading when={null}>Sessions</PaneHeading>
      <div className="mt-5">
        <LoadFailed
          inline
          message="Could not load the sessions."
          query={query}
        />
      </div>
    </GuildStage>
  );
}

function FirstStep({ community }: Readonly<{ community: Community }>) {
  const { canStartSeries } = useEventActions(community.slug);
  useGuildNerve(community.slug, THE_RING);
  return (
    <GuildStage>
      <PaneHeading when="The first session is still ahead">
        Every strand starts with one talk
      </PaneHeading>
      <p className="text-muted-foreground mt-4 max-w-[46ch] text-base">
        {canStartSeries
          ? "Pick a date, and the first subjects take shape from there."
          : "An organizer sets the first date. Subjects can be asked for already."}
      </p>
      <div className="mt-6 flex flex-wrap gap-2">
        {canStartSeries ? (
          <Link
            to={`/communities/${community.slug}/schedule`}
            state={{ create: "series" }}
            className={buttonClass("primary")}
          >
            Schedule a session
          </Link>
        ) : (
          <Link
            to={`/communities/${community.slug}/backlog`}
            className={buttonClass("primary")}
          >
            Ask for a subject
          </Link>
        )}
      </div>
    </GuildStage>
  );
}

function Pane({ slug, stop }: Readonly<{ slug: string; stop: Stop }>) {
  if (stop.projected !== null)
    return <ProjectedPane slug={slug} entry={stop.projected} at={stop.at} />;
  if (stop.id === null) return null;
  return <SessionPane slug={slug} sessionId={stop.id} title={stop.title} />;
}

function Travelled({
  community,
  guild,
  stops,
}: Readonly<{ community: Community; guild: GuildStrands; stops: Stop[] }>) {
  const { slug } = community;
  const stage = useRef<HTMLElement>(null);
  const travel = useSessionTravel(stops, stage);
  const { place, current, goTo } = travel;
  const columns = guild.sessions.length;
  const column = drawnColumn(
    columns,
    Math.max(0, Math.min(columns - 1, columnOfStop(stops, place))),
  );
  useGuildNerve(
    slug,
    useMemo(() => ({ kind: "near" as const, column }), [column]),
  );
  useNeighboursReady(stops, place);
  const stop = stops[place];
  if (stop === undefined) return null;
  return (
    <GuildStage
      stageRef={stage}
      line={
        <>
          <TimeScrubber
            stops={stops}
            strandCount={guild.strands.length}
            travel={travel}
            title={stop.title ?? "Session"}
          />
          {place !== current && (
            <Button
              variant="secondary"
              className="absolute right-0 bottom-full mb-1"
              onPress={() => goTo(current)}
            >
              Back to the present
            </Button>
          )}
        </>
      }
    >
      <div
        key={stop.id ?? "projected"}
        className="flex min-h-0 flex-col motion-safe:animate-[pane-in_260ms_var(--ease-standard,ease-out)]"
      >
        <Pane slug={slug} stop={stop} />
      </div>
    </GuildStage>
  );
}

function useUpcomingDates(slug: string) {
  const now = useNow();
  const [from] = useState(() => startOfTodayUtc(now));
  return useSchedule(slug, from, addDaysIso(from, HORIZON_STEP_DAYS));
}

/**
 * The guild's time, standing at what comes next: move along it with the line, the arrow keys, a
 * sideways wheel or a finger, and each session tells what it held or what it still has room for.
 */
export function GuildTime({ community }: Readonly<{ community: Community }>) {
  const { slug } = community;
  const strands = useStrands(slug);
  const schedule = useUpcomingDates(slug);
  const guild = strands.data;
  const stops = useMemo(
    () => stopsOf(guild?.sessions ?? [], schedule.data ?? []),
    [guild, schedule.data],
  );
  if (failedToLoad(strands)) {
    return <SessionsUnread community={community} query={strands} />;
  }
  if (guild === undefined || stillLoading(schedule)) {
    return (
      <GuildStage>
        <div role="status" aria-label="Loading the sessions">
          <Skeleton className="h-5 w-52" />
          <Skeleton className="mt-3 h-12 w-4/5" />
          <Skeleton className="mt-6 h-14" />
        </div>
      </GuildStage>
    );
  }
  if (stops.length === 0) return <FirstStep community={community} />;
  return <Travelled community={community} guild={guild} stops={stops} />;
}
