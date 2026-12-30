import { useState } from "react";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { SegmentedControl } from "@/components/ui/SegmentedControl";
import { useHealthSnapshot } from "@/features/health/api/use-health";
import { useHelpRights } from "@/features/health/api/use-help-rights";
import { useOpenWork } from "@/features/health/api/use-open-work";
import type { HealthSnapshot } from "@/features/health/domain/health";
import type { HelpRights, OpenWork } from "@/features/health/domain/help";
import {
  payoffHelp,
  rhythmHelp,
  stageHelp,
} from "@/features/health/domain/help";
import { summaryOf } from "@/features/health/domain/summary";
import { windowDaysOf } from "@/features/health/domain/window";
import { ActivityFigure } from "@/features/health/ui/figure/ActivityFigure";
import { WindowReadings } from "@/features/health/ui/figure/WindowReadings";
import { AliveQuestion } from "@/features/health/ui/questions/AliveQuestion";
import { CarriedQuestion } from "@/features/health/ui/questions/CarriedQuestion";
import { HelpLine } from "@/features/health/ui/questions/HelpLine";
import { PayoffQuestion } from "@/features/health/ui/questions/PayoffQuestion";
import { QuietCommunityCard } from "@/features/health/ui/QuietCommunityCard";
import { ApiError } from "@/lib/api-client";
import { failedToLoad } from "@/lib/failed-to-load";

const WINDOWS = [
  { id: "30d", label: "30 days" },
  { id: "90d", label: "90 days" },
  { id: "180d", label: "180 days" },
];

function WithoutSnapshot({
  read,
}: Readonly<{ read: ReturnType<typeof useHealthSnapshot> }>) {
  if (!failedToLoad(read)) {
    return <p className="text-muted-foreground mt-6">Loading…</p>;
  }
  if (read.error instanceof ApiError && read.error.status === 403) {
    return (
      <p role="alert" className="text-foreground mt-6 text-lg">
        Community health is not open to this account.
      </p>
    );
  }
  return (
    <div className="mt-6">
      <LoadFailed
        inline
        message="Could not load the health snapshot."
        query={read}
      />
    </div>
  );
}

/** The statuses and their headline facts as the page's own title. */
function Headline({ snapshot }: Readonly<{ snapshot: HealthSnapshot }>) {
  return (
    <h1 className="font-display text-muted-foreground max-w-[24ch] text-[2rem] leading-[1.08] font-semibold tracking-[-0.035em] text-balance md:max-w-[30ch] md:text-[3.25rem]">
      {summaryOf(snapshot).map(({ text, emphasised }, index) =>
        emphasised ? (
          <strong
            key={`${index}-${text}`}
            className="text-foreground font-semibold"
          >
            {text}
          </strong>
        ) : (
          text
        ),
      )}
    </h1>
  );
}

function Questions({
  snapshot,
  slug,
  open,
}: Readonly<{
  snapshot: HealthSnapshot;
  slug: string;
  open: Readonly<{ work: OpenWork; rights: HelpRights }> | undefined;
}>) {
  const base = `/communities/${slug}`;
  return (
    <>
      <CarriedQuestion
        snapshot={snapshot}
        help={
          open && <HelpLine help={stageHelp(base, open.work, open.rights)} />
        }
      />
      <AliveQuestion
        snapshot={snapshot}
        help={
          open && (
            <HelpLine
              help={rhythmHelp(
                base,
                open.work,
                snapshot.cadence.nextSessionAt,
                open.rights,
              )}
            />
          )
        }
      />
      <PayoffQuestion
        snapshot={snapshot}
        help={
          open && <HelpLine help={payoffHelp(base, open.work, open.rights)} />
        }
      />
    </>
  );
}

function Dashboard({
  snapshot,
  slug,
}: Readonly<{ snapshot: HealthSnapshot; slug: string }>) {
  const rights = useHelpRights(slug);
  const work = useOpenWork(slug);
  const dormant = snapshot.cadence.rhythm === "DORMANT";
  return (
    <>
      <section aria-label="Activity" className="mt-12 md:mt-16">
        <WindowReadings snapshot={snapshot} />
        <div className="mt-12 mb-14 md:mt-16 md:mb-20">
          <ActivityFigure snapshot={snapshot} />
        </div>
      </section>
      {dormant && (
        <QuietCommunityCard
          slug={slug}
          joins={snapshot.membershipGrowth.joins}
          canSchedule={rights?.schedule === true}
        />
      )}
      <Questions
        snapshot={snapshot}
        slug={slug}
        open={work && rights && !dormant ? { work, rights } : undefined}
      />
    </>
  );
}

/**
 * The summary, the window drawn as one figure, then a question at a time with its findings beside
 * its evidence. Everything drawn describes the window the data came from, never the control's
 * newer selection: during a refetch those disagree.
 */
export function HealthView({ slug }: Readonly<{ slug: string }>) {
  const [windowId, setWindowId] = useState("90d");
  const snapshot = useHealthSnapshot(slug, windowId);
  const { data } = snapshot;
  const days = windowDaysOf(data?.window ?? windowId);

  return (
    <div className="flex flex-col">
      <header>
        <div className="mb-8 flex flex-wrap items-center justify-between gap-x-6 gap-y-4 md:mb-10">
          <p className="text-foreground text-sm font-medium">
            Last {days} days, compared with the {days} days before
          </p>
          <SegmentedControl
            label="Window"
            hideLabel
            value={windowId}
            options={WINDOWS}
            onChange={setWindowId}
          />
        </div>
        {data ? (
          <Headline snapshot={data} />
        ) : (
          <h1 className="font-display text-foreground text-4xl font-semibold tracking-[-0.035em] md:text-5xl">
            Health
          </h1>
        )}
      </header>
      {data === undefined && <WithoutSnapshot read={snapshot} />}
      {data && <Dashboard snapshot={data} slug={slug} />}
    </div>
  );
}
