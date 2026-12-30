import { FileText, Heart, Video } from "lucide-react";
import type { ReactNode } from "react";

import {
  MorphPart,
  sessionMorphId,
} from "@/components/patterns/morph/MorphPart";
import type { Memory } from "@/features/events/domain/memory";
import { isAwaitingAnswer } from "@/features/events/domain/memory";
import { slotsOf, timeLabel } from "@/features/events/domain/schedule";
import { isOpen } from "@/features/events/domain/slot";
import { SessionMorphLink } from "@/features/events/ui/SessionMorphLink";
import { SessionSubjects } from "@/features/events/ui/timeline/SessionSubjects";
import { accessibleName } from "@/features/events/ui/timeline/timeline";
import { useTitleMorphId } from "@/features/events/ui/title-morph";

interface Props {
  memory: Memory;
  label: string;
  href: string;
  canManage: boolean;
}

function counted(count: number, noun: string): string {
  return `${count} ${noun}${count === 1 ? "" : "s"}`;
}

/** Seen, not heard: the link's name speaks every trace, so the list stays out of the way. */
function Trace({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <li aria-hidden="true" className="inline-flex items-center gap-1">
      {children}
    </li>
  );
}

function Traces({ traces }: Readonly<{ traces: Memory["traces"] }>) {
  const { loves, recorded, artifacts } = traces;
  return (
    <ul className="text-muted-foreground mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">
      {loves > 0 && (
        <Trace>
          <Heart size={14} aria-hidden="true" />
          <span aria-hidden="true">{loves}</span>
        </Trace>
      )}
      {recorded && (
        <Trace>
          <Video size={14} aria-hidden="true" />
          <span aria-hidden="true">Recording</span>
        </Trace>
      )}
      {artifacts > 0 && (
        <Trace>
          <FileText size={14} aria-hidden="true" />
          <span aria-hidden="true">{counted(artifacts, "artifact")}</span>
        </Trace>
      )}
    </ul>
  );
}

function spokenTraces({ loves, recorded, artifacts }: Memory["traces"]) {
  return [
    loves > 0 ? counted(loves, "love") : null,
    recorded ? "recording" : null,
    artifacts > 0 ? counted(artifacts, "artifact") : null,
  ].filter((part) => part !== null);
}

/** The timeline card's name, then what a sighted reader sees under it: traces or the open answer. */
function memoryName(memory: Memory, label: string, canManage: boolean): string {
  const name = accessibleName(memory.entry, label);
  if (!isAwaitingAnswer(memory.entry)) {
    return [name, ...spokenTraces(memory.traces)].join(", ");
  }
  return canManage ? `${name}, awaiting an answer` : name;
}

function metaLine({ entry }: Memory): string {
  const talks = slotsOf(entry).filter((slot) => !isOpen(slot)).length;
  return [timeLabel(entry), talks > 0 ? counted(talks, "talk") : null]
    .filter((part) => part !== null)
    .join(", ");
}

export function MemoryCard({
  memory,
  label,
  href,
  canManage,
}: Readonly<Props>) {
  const { entry, traces } = memory;
  const { sessionId } = entry;
  const morphId = sessionId === null ? undefined : sessionMorphId(sessionId);
  const titleMorphId = useTitleMorphId(sessionId, label, morphId);
  const awaiting = isAwaitingAnswer(entry);
  const meta = metaLine(memory);

  return (
    <MorphPart part="surface" id={morphId}>
      <SessionMorphLink
        sessionId={sessionId}
        to={href}
        aria-label={memoryName(memory, label, canManage)}
        className="woven-card woven-card-live block px-4 py-3 sm:px-5"
      >
        <MorphPart part="title" id={titleMorphId}>
          <span className="font-display text-foreground inline-block max-w-full text-xl leading-snug font-semibold tracking-[-0.02em] break-words">
            {label}
          </span>
        </MorphPart>
        {meta !== "" && (
          <p className="text-muted-foreground mt-0.5 text-sm">{meta}</p>
        )}
        <div className="flex flex-wrap gap-x-8">
          <SessionSubjects sessionId={sessionId} />
          {!awaiting && <Traces traces={traces} />}
        </div>
        {awaiting && canManage && (
          <span className="bg-surface-sunken text-muted-foreground mt-2 block w-fit rounded-full px-2.5 py-0.5 text-sm">
            Awaiting an answer
          </span>
        )}
      </SessionMorphLink>
    </MorphPart>
  );
}
