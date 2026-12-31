import { memo } from "react";

import type { Memory } from "@/features/events/domain/memory";
import {
  agoLabel,
  isAwaitingAnswer,
  shortAgoLabel,
} from "@/features/events/domain/memory";
import { entryDayIso } from "@/features/events/domain/occurrence-day";
import { MemoryCard } from "@/features/events/ui/timeline/MemoryCard";
import { RailKnot } from "@/features/events/ui/timeline/RailKnot";
import { dateParts, entryAtMs } from "@/features/events/ui/timeline/timeline";
import { entryKnot } from "@/features/events/ui/timeline/timeline-threads";
import {
  DateCell,
  rowGridClass,
} from "@/features/events/ui/timeline/TimelineRow";
import { useSessionPaint } from "@/features/events/ui/timeline/use-session-paint";
import { cn } from "@/lib/cn";

interface Props {
  memory: Memory;
  label: string;
  href: string;
  todayIso: string;
  canManage: boolean;
  arriving?: boolean;
}

function MemoryRowView({
  memory,
  label,
  href,
  todayIso,
  canManage,
  arriving = false,
}: Readonly<Props>) {
  const { entry } = memory;
  const iso = entryDayIso(entry);
  const ago = agoLabel(iso, todayIso);
  const paint = useSessionPaint(entry.sessionId);
  return (
    <li
      style={paint}
      className={cn(
        "timeline-row group relative pb-3 focus-within:z-10 hover:z-10",
        rowGridClass,
        arriving && "memory-arrive",
      )}
      data-at={entryAtMs(entry)}
    >
      <div className="pt-3 pr-1.5 text-right">
        {iso !== "" && (
          <DateCell
            parts={dateParts(iso, todayIso)}
            ghost={false}
            caption={{ full: ago, short: shortAgoLabel(ago) }}
          />
        )}
      </div>
      <RailKnot
        name={entryKnot(entry)}
        stop={isAwaitingAnswer(entry) ? "planned" : "held"}
      />
      <MemoryCard
        memory={memory}
        label={label}
        href={href}
        canManage={canManage}
      />
    </li>
  );
}

const sameRow = (a: Readonly<Props>, b: Readonly<Props>) =>
  a.memory.entry === b.memory.entry &&
  a.memory.traces === b.memory.traces &&
  a.label === b.label &&
  a.href === b.href &&
  a.todayIso === b.todayIso &&
  a.canManage === b.canManage &&
  a.arriving === b.arriving;

/** A memory the page re-derives is a new object each render, so rows compare what they show. */
export const MemoryRow = memo(MemoryRowView, sameRow);
