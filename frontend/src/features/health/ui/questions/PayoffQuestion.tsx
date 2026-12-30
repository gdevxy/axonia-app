import type { ReactNode } from "react";

import { formatAverage } from "@/components/patterns/average-bars/format-average";
import type { HealthSnapshot } from "@/features/health/domain/health";
import { EvidenceTitle } from "@/features/health/ui/questions/Facts";
import { Answer, Question } from "@/features/health/ui/questions/Question";
import { ReuseNarrowing } from "@/features/health/ui/questions/ReuseNarrowing";
import { RoomAverages } from "@/features/health/ui/questions/RoomAverages";
import { pluralWord } from "@/lib/plural";

/** The deepest reading there is: what was learned when that is what pays off, else what was reused. */
function PayoffAnswer({ snapshot }: Readonly<{ snapshot: HealthSnapshot }>) {
  const { payoff, learning, reuse } = snapshot;
  if (payoff.code === learning.status.code && learning.learned !== null) {
    return (
      <Answer
        value={formatAverage(learning.learned)}
        unit="out of 10"
        caption="learned, by the people in the room"
      />
    );
  }
  if (reuse.helped > 0) {
    return (
      <Answer
        value={reuse.helped}
        unit={pluralWord(reuse.helped, "time")}
        caption="the Library is confirmed to have helped"
      />
    );
  }
  if (reuse.saves > 0) {
    return (
      <Answer
        value={reuse.saves}
        unit={pluralWord(reuse.saves, "save")}
        caption="and no confirmation of help so far"
      />
    );
  }
  return (
    <Answer
      value={reuse.opened}
      unit={pluralWord(reuse.opened, "opening")}
      caption="of what the Library holds"
    />
  );
}

/** Paying off means knowledge was reused or people learned, so both readings stand together. */
export function PayoffQuestion({
  snapshot,
  help,
}: Readonly<{ snapshot: HealthSnapshot; help?: ReactNode }>) {
  return (
    <Question
      id="payoff"
      title="Is it paying off?"
      status={snapshot.payoff}
      snapshot={snapshot}
      answer={<PayoffAnswer snapshot={snapshot} />}
      help={help}
    >
      <EvidenceTitle>What happens to the Library</EvidenceTitle>
      <ReuseNarrowing reuse={snapshot.reuse} />
      <RoomAverages learning={snapshot.learning} />
    </Question>
  );
}
