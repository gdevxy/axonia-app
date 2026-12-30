import { Fragment, type ReactNode } from "react";

import { runSheet } from "@/features/events/domain/run-sheet";
import type { Session } from "@/features/events/domain/session";
import {
  distinctPresenters,
  slotCount,
} from "@/features/events/domain/session";
import type { SessionPhase } from "@/features/events/domain/session-phase";
import { isOpen } from "@/features/events/domain/slot";
import { talksOf } from "@/features/events/domain/talk-strands";
import { dayLabel, hoursLabel } from "@/features/events/ui/session-when";
import { plural } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";

function counted(count: number, noun: string): string | null {
  return count === 0 ? null : plural(count, noun);
}

function freePlaces(session: Session, phase: SessionPhase): number {
  if (phase !== "upcoming" && phase !== "awaiting") return 0;
  return talksOf(session).filter(({ slot }) => isOpen(slot)).length;
}

/** What the room was, once somebody recorded it. */
function audienceFacts(session: Session, phase: SessionPhase): ReactNode[] {
  const { attendedCount, selfAttended } = session.audience;
  if (phase !== "held" || attendedCount === null) return [];
  const count = `${attendedCount} in the room`;
  if (!selfAttended) return [count];
  return [
    count,
    <strong key="self" className="text-foreground font-semibold">
      attended
    </strong>,
  ];
}

function overrunFact(session: Session, phase: SessionPhase): ReactNode {
  const { overrunMinutes } = runSheet(session);
  if (phase !== "held" || overrunMinutes === 0) return null;
  return (
    <span className="text-warning-ink whitespace-nowrap">
      {overrunMinutes} min over
    </span>
  );
}

/** The hard facts of a session as one sentence, each stated once. */
export function SessionFacts({
  session,
  phase,
}: Readonly<{ session: Session; phase: SessionPhase }>) {
  const now = useNow();
  const free = freePlaces(session, phase);
  const facts = [
    dayLabel(session, now),
    hoursLabel(session, now),
    overrunFact(session, phase),
    session.place.location,
    counted(slotCount(session), "talk"),
    counted(distinctPresenters(session).length, "presenter"),
    free > 0 ? (
      <strong
        key="free"
        className="text-foreground font-semibold whitespace-nowrap"
      >
        {plural(free, "free place")}
      </strong>
    ) : null,
    ...audienceFacts(session, phase),
  ].filter((fact) => fact !== null);
  return (
    <p className="text-muted-foreground max-w-[64ch] text-base leading-relaxed text-pretty md:text-lg">
      {facts.map((fact, index) => (
        // The facts are a fixed list in a fixed order: nothing is ever moved within it.
        // oxlint-disable-next-line react/no-array-index-key
        <Fragment key={index}>
          {index > 0 && ", "}
          <span>{fact}</span>
        </Fragment>
      ))}
    </p>
  );
}
