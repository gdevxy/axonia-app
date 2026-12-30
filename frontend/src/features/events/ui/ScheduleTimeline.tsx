// frontend/src/features/events/ui/ScheduleTimeline.tsx
import {
  type MouseEvent as ReactMouseEvent,
  type ReactNode,
  useRef,
  useState,
} from "react";

import { ThreadField } from "@/components/woven/ThreadField";
import type { Memory } from "@/features/events/domain/memory";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { presenterIdsOf } from "@/features/events/domain/schedule";
import {
  type MenuState,
  ScheduleContextMenu,
} from "@/features/events/ui/ScheduleContextMenu";
import { MemoriesSection } from "@/features/events/ui/timeline/MemoriesSection";
import { ribbonValueText } from "@/features/events/ui/timeline/ribbon-value-text";
import { RibbonBar } from "@/features/events/ui/timeline/RibbonBar";
import { StickyBand } from "@/features/events/ui/timeline/StickyBand";
import type { TimelineItem } from "@/features/events/ui/timeline/timeline";
import {
  buildTimeline,
  entryAtMs,
  entryKey,
  occurrenceHref,
} from "@/features/events/ui/timeline/timeline";
import {
  GapRow,
  MonthRow,
  StateMessages,
  TodayOrigin,
} from "@/features/events/ui/timeline/timeline-rows";
import { useTimelineThreads } from "@/features/events/ui/timeline/timeline-threads";
import { TimelineRow } from "@/features/events/ui/timeline/TimelineRow";
import {
  useGrowWhenNear,
  useHorizon,
} from "@/features/events/ui/timeline/use-horizon";
import { useMemoryStream } from "@/features/events/ui/timeline/use-memory-stream";
import { useTailRoom } from "@/features/events/ui/timeline/use-tail-room";
import { useTimelineScroll } from "@/features/events/ui/timeline/use-timeline-scroll";
import { useUsers } from "@/features/identity/api/use-users";

interface Props {
  slug: string;
  /** Start of today UTC: the timeline's origin, from which it loads ahead as the reader nears its end. */
  fromIso: string;
  canManage?: boolean;
  /** The page controls, held above the ribbon so they stay in reach wherever the reader is. */
  header: ReactNode;
}

function presenterIdsIn(items: TimelineItem[]): string[] {
  const ids = new Set(
    items.flatMap((i) => (i.kind === "entry" ? presenterIdsOf(i.entry) : [])),
  );
  return [...ids].sort((a, b) => a.localeCompare(b));
}

function loadOlderOf(
  query: ReturnType<typeof useMemoryStream>["memoriesQuery"],
) {
  if (!query.hasNextPage || query.isFetchingNextPage) return null;
  return () => void query.fetchNextPage();
}

function oldestOf(memories: Memory[]): number {
  return Math.min(Infinity, ...memories.map((m) => entryAtMs(m.entry)));
}

const labelOf = (entry: ScheduleEntry) => entry.displayTitle;

function entriesOf(memories: Memory[], ahead: ScheduleEntry[]) {
  return [...memories.map((memory) => memory.entry), ...ahead];
}

export function ScheduleTimeline({
  slug,
  fromIso,
  canManage = false,
  header,
}: Readonly<Props>) {
  const [menu, setMenu] = useState<MenuState | null>(null);
  const rootRef = useRef<HTMLDivElement>(null);
  const todayRef = useRef<HTMLDivElement>(null);
  const [end, setEnd] = useState<HTMLDivElement | null>(null);
  const { scheduleQuery, reachedMs, reachForward, complete, growWhenNear } =
    useHorizon(slug, fromIso);
  useGrowWhenNear(end, growWhenNear);
  const { now, ahead, memories, arriving, memoriesQuery } = useMemoryStream(
    slug,
    scheduleQuery.data,
  );
  const nowMs = now.getTime();
  const ready = !scheduleQuery.isLoading && !memoriesQuery.isLoading;
  const { lens, scrollToAt, scroller } = useTimelineScroll({
    rootRef,
    todayRef,
    ready,
    memoryCount: memories.length,
  });

  // fromIso is start-of-today UTC (SchedulePage computes it), so it doubles as the timeline origin.
  const items = buildTimeline(ahead, fromIso);
  useTailRoom(rootRef, complete);
  const usersQuery = useUsers(presenterIdsIn(items));
  const users = usersQuery.data ?? {};

  const threads = useTimelineThreads(
    slug,
    memories
      .map(({ entry }) => entry)
      .sort((a, b) => entryAtMs(a) - entryAtMs(b)),
    items.flatMap((item) => (item.kind === "entry" ? [item.entry] : [])),
  );

  function renderItem(item: TimelineItem, idx: number) {
    if (item.kind === "month")
      return <MonthRow key={`month-${item.label}-${idx}`} label={item.label} />;
    if (item.kind === "gap")
      return <GapRow key={`gap-${idx}`} weeks={item.weeks} />;
    const label = labelOf(item.entry);
    return (
      <TimelineRow
        key={entryKey(item.entry, idx)}
        entry={item.entry}
        nextUp={item.nextUp}
        label={label}
        href={occurrenceHref(item.entry, slug)}
        todayIso={fromIso}
        users={users}
        {...(canManage
          ? {
              onContextMenu: (event: ReactMouseEvent) => {
                event.preventDefault();
                setMenu({
                  target: { kind: "entry", entry: item.entry, label },
                  x: event.clientX,
                  y: event.clientY,
                });
              },
            }
          : {})}
      />
    );
  }

  return (
    <div
      ref={rootRef}
      className="relative flex flex-col [overflow-anchor:none]"
    >
      <StickyBand>
        {header}
        <RibbonBar
          slug={slug}
          todayIso={fromIso}
          nowMs={nowMs}
          lens={lens}
          hasContent={items.length > 0 || memories.length > 0}
          ready={ready}
          oldestShownMs={oldestOf(memories)}
          reachedMs={reachedMs}
          reachForward={reachForward}
          memoriesQuery={memoriesQuery}
          valueText={ribbonValueText(entriesOf(memories, ahead), {
            labelOf,
            nowMs,
            todayIso: fromIso,
          })}
          scrollToAt={scrollToAt}
        />
      </StickyBand>
      <ThreadField threads={threads}>
        <MemoriesSection
          memories={memories}
          arriving={arriving}
          slug={slug}
          todayIso={fromIso}
          canManage={canManage}
          labelOf={labelOf}
          loadOlder={loadOlderOf(memoriesQuery)}
          isError={memoriesQuery.isError}
          scroller={scroller}
        />
        <div className="relative flex flex-col pt-1.5">
          <TodayOrigin ref={todayRef} todayIso={fromIso} atMs={nowMs} />
          <StateMessages
            query={scheduleQuery}
            count={items.length}
            complete={complete}
          />
          <ul className="flex flex-col">{items.map(renderItem)}</ul>
          {menu && (
            <ScheduleContextMenu
              slug={slug}
              target={menu.target}
              x={menu.x}
              y={menu.y}
              canManage={canManage}
              canStartSeries={false}
              onClose={() => setMenu(null)}
            />
          )}
        </div>
      </ThreadField>
      <div ref={setEnd} data-tail-room="" aria-hidden="true" />
    </div>
  );
}
