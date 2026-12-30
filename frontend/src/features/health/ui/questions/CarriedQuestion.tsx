import type { ReactNode } from "react";

import type { HealthSnapshot } from "@/features/health/domain/health";
import {
  EvidenceTitle,
  Fact,
  Facts,
  NothingToDraw,
} from "@/features/health/ui/questions/Facts";
import { Answer, Question } from "@/features/health/ui/questions/Question";
import { ShareBar } from "@/features/health/ui/questions/ShareBar";
import { StageFan } from "@/features/health/ui/questions/StageFan";
import { plural, pluralWord } from "@/lib/plural";

type Stage = HealthSnapshot["stage"];
type Reach = HealthSnapshot["reach"];

function StageAnswer({ stage }: Readonly<{ stage: Stage }>) {
  if (stage.talks === 0) return <Answer value={0} caption="talks given" />;
  if (stage.speakers === 1) {
    return <Answer value={1} caption="speaker on stage" />;
  }
  return (
    <Answer
      value={stage.speakersForHalf}
      caption={
        stage.speakersForHalf === 1
          ? "speaker gives half the talks"
          : "speakers give half the talks"
      }
    />
  );
}

function unitsOf({ departments, businessUnits }: Reach): string | null {
  const parts = [
    departments > 0 ? plural(departments, "department") : null,
    businessUnits > 0 ? plural(businessUnits, "business unit") : null,
  ].filter((part) => part !== null);
  return parts.length === 0 ? null : parts.join(" and ");
}

function reachLine(reach: Reach): string | null {
  if (!reach.available) {
    return "Teams on stage unavailable: no speaker has team data.";
  }
  const units = unitsOf(reach);
  const partial =
    reach.speakersWithUnit < reach.totalSpeakers
      ? `${reach.speakersWithUnit} of ${reach.totalSpeakers} speakers with team data`
      : null;
  const said = [units, partial].filter((part) => part !== null);
  return said.length === 0 ? null : `${said.join(". ")}.`;
}

/** Counts only, never a unit's name, with its own coverage stated when it is partial. */
function Speakers({ stage, reach }: Readonly<{ stage: Stage; reach: Reach }>) {
  const line = reachLine(reach);
  return (
    <>
      <Facts>
        <Fact
          value={stage.speakers}
          trend={stage.trend}
          caption={pluralWord(stage.speakers, "speaker")}
        />
        {reach.available && (
          <Fact
            value={reach.teams}
            trend={reach.trend}
            caption={`${pluralWord(reach.teams, "team")} on stage`}
          />
        )}
      </Facts>
      {line !== null && (
        <p className="text-muted-foreground mt-4 text-xs">{line}</p>
      )}
    </>
  );
}

export function CarriedQuestion({
  snapshot,
  help,
}: Readonly<{ snapshot: HealthSnapshot; help?: ReactNode }>) {
  const { stage, curation, reach } = snapshot;
  return (
    <Question
      id="carried"
      title="Who carries it?"
      status={stage.status}
      snapshot={snapshot}
      answer={<StageAnswer stage={stage} />}
      help={help}
    >
      <EvidenceTitle>From speakers to the stage</EvidenceTitle>
      {stage.talks === 0 ? (
        <NothingToDraw>Nobody took the stage in this window.</NothingToDraw>
      ) : (
        <>
          <StageFan
            shares={stage.distribution}
            strong={stage.speakersForHalf}
          />
          <Speakers stage={stage} reach={reach} />
        </>
      )}
      {curation.acts > 0 && <ShareBar share={curation.topShare} />}
    </Question>
  );
}
