import { CalendarDays } from "lucide-react";
import type { ReactNode } from "react";

import { MemberFacepile } from "@/components/patterns/MemberFacepile";
import type { LobbyItem } from "@/features/community/domain/lobby";
import { LiveDot } from "@/features/community/ui/lobby/lobby-art";
import {
  NOTHING_SCHEDULED,
  sessionName,
  sessionWhen,
} from "@/features/community/ui/lobby/lobby-copy";
import type { LobbyFaces } from "@/features/community/ui/lobby/use-lobby-faces";
import { pluralWord } from "@/lib/plural";

const CROWD = 12;

const LABEL =
  "font-display text-foreground text-base font-semibold tracking-[-0.015em]";

export function Stat({
  value,
  noun,
  verb = "",
}: Readonly<{ value: number; noun: string; verb?: string }>) {
  return (
    <div className="text-muted-foreground flex flex-col text-xs">
      <span className="font-display text-foreground text-3xl font-semibold tracking-[-0.03em] tabular-nums">
        {value}
      </span>
      {verb === ""
        ? pluralWord(value, noun)
        : `${pluralWord(value, noun)} ${verb}`}
    </div>
  );
}

function LatelyLine({ text, note }: Readonly<{ text: string; note: string }>) {
  return (
    <li className="flex flex-col py-3">
      <span className="text-foreground font-medium">{text}</span>
      <span className="text-muted-foreground text-xs">{note}</span>
    </li>
  );
}

/** The latest held session, artifact shared and topic proposed, each left out when there is none. */
export function LatelyInside({
  item,
  now,
}: Readonly<{ item: LobbyItem; now: Date }>) {
  const { latestSession, lately } = item;
  const lines: ReactNode[] = [];
  if (latestSession !== null) {
    lines.push(
      <LatelyLine
        key="session"
        text={sessionName(latestSession)}
        note={`Held ${sessionWhen(latestSession, now)}`}
      />,
    );
  }
  if (lately.artifactTitle !== null) {
    lines.push(
      <LatelyLine
        key="artifact"
        text={lately.artifactTitle}
        note="Latest shared"
      />,
    );
  }
  if (lately.topicTitle !== null) {
    lines.push(
      <LatelyLine key="topic" text={lately.topicTitle} note="Idea proposed" />,
    );
  }
  if (lines.length === 0) return null;
  return (
    <section className="flex flex-col gap-1">
      <h3 className={LABEL}>Lately inside</h3>
      <ul className="divide-border flex flex-col divide-y">{lines}</ul>
    </section>
  );
}

export function WhoIsHere({
  item,
  faces,
}: Readonly<{ item: LobbyItem; faces: LobbyFaces }>) {
  const shown = faces(item, CROWD);
  const more = item.memberCount - shown.length;
  return (
    <section className="flex flex-col gap-3">
      <h3 className={LABEL}>Who is here</h3>
      <div className="flex items-center gap-3">
        <MemberFacepile members={shown} max={CROWD} size="size-9 text-xs" />
        {more > 0 && (
          <span className="text-muted-foreground text-sm font-semibold tabular-nums">
            +{more}
          </span>
        )}
      </div>
    </section>
  );
}

export function NextSession({
  item,
  now,
}: Readonly<{ item: LobbyItem; now: Date }>) {
  const session = item.nextSession;
  return (
    <section className="flex flex-col gap-2">
      <h3 className={LABEL}>Next session</h3>
      <div className="flex flex-col gap-1">
        {session === null ? (
          <span className="text-muted-foreground">{NOTHING_SCHEDULED}</span>
        ) : (
          <>
            <span className="text-foreground font-semibold">
              {sessionName(session)}
            </span>
            <span className="text-muted-foreground flex items-center gap-2 text-xs">
              {item.nextSessionThisWeek ? (
                <LiveDot />
              ) : (
                <CalendarDays size={14} aria-hidden />
              )}
              {sessionWhen(session, now)}
            </span>
          </>
        )}
      </div>
    </section>
  );
}
