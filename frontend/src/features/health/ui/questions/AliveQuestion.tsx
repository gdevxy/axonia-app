import type { ReactNode } from "react";

import type { HealthSnapshot } from "@/features/health/domain/health";
import { rhythmWord } from "@/features/health/domain/rhythm";
import { dayMonth, wholeDaysBetween } from "@/features/health/domain/window";
import {
  EvidenceTitle,
  Fact,
  Facts,
} from "@/features/health/ui/questions/Facts";
import { Answer, Question } from "@/features/health/ui/questions/Question";
import { RhythmArcs } from "@/features/health/ui/questions/RhythmArcs";
import { plural, pluralWord } from "@/lib/plural";

/**
 * The median gap when the window has one; otherwise how long the community has been quiet, read
 * from the snapshot's own instant. A community without a past session has neither.
 */
function GapAnswer({ snapshot }: Readonly<{ snapshot: HealthSnapshot }>) {
  const { cadence, generatedAt } = snapshot;
  const { medianGapDays, lastHeldAt } = cadence;
  if (medianGapDays !== null) {
    const word = rhythmWord(cadence).toLowerCase();
    return (
      <Answer
        value={medianGapDays === 0 ? "Under a" : medianGapDays}
        unit={medianGapDays === 0 ? "day" : pluralWord(medianGapDays, "day")}
        caption={`typical gap between sessions, ${word}`}
      />
    );
  }
  if (lastHeldAt === null) {
    return <Answer value={0} caption="past sessions so far" />;
  }
  const days = wholeDaysBetween(lastHeldAt, generatedAt);
  return (
    <Answer
      value={days}
      unit={pluralWord(days, "day")}
      caption="since the last session"
    />
  );
}

function nextLine(nextSessionAt: string | null): string {
  if (nextSessionAt === null) return "No session is scheduled.";
  return `Next session on ${dayMonth(Date.parse(nextSessionAt))}.`;
}

export function AliveQuestion({
  snapshot,
  help,
}: Readonly<{ snapshot: HealthSnapshot; help?: ReactNode }>) {
  const { cadence, engagement, interest, attendance, people } = snapshot;
  return (
    <Question
      id="alive"
      title="Is it alive?"
      status={cadence.status}
      snapshot={snapshot}
      answer={
        <>
          <GapAnswer snapshot={snapshot} />
          <p className="text-foreground mt-2 text-base font-medium">
            {nextLine(cadence.nextSessionAt)}
          </p>
        </>
      }
      help={help}
    >
      <EvidenceTitle>The time between sessions</EvidenceTitle>
      <RhythmArcs snapshot={snapshot} />
      <Facts>
        <Fact
          value={attendance.attended}
          trend={attendance.trend}
          caption="attended"
        />
        <Fact
          value={interest.people}
          trend={interest.trend}
          caption="said they would go"
        />
        <Fact
          value={engagement.loves}
          trend={engagement.trend}
          caption={`${pluralWord(engagement.loves, "love")} given`}
        />
      </Facts>
      {people.unrecordedSessions > 0 && (
        <p className="text-muted-foreground mt-4 text-xs">
          Audience not recorded for{" "}
          {plural(people.unrecordedSessions, "held session")}
        </p>
      )}
    </Question>
  );
}
