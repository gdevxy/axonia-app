import { useEffect, useState } from "react";
import type { Key } from "react-aria-components";
import { useSearchParams } from "react-router-dom";

import { Dialog } from "@/components/ui/Dialog";
import { CommunitySavedSessions } from "@/features/bookmarks/ui/CommunitySavedSessions";
import { useContributionPolicy } from "@/features/community/api/use-contribution-policy";
import { useIsOrganizer } from "@/features/community/api/use-organizer";
import type { MonthPosition } from "@/features/events/domain/schedule-position";
import {
  currentMonth,
  formatMonthParam,
  parseMonthParam,
} from "@/features/events/domain/schedule-position";
import { startOfTodayUtc } from "@/features/events/domain/schedule-window";
import { CALENDAR_BLOCK } from "@/features/events/ui/calendar-layout";
import { CalendarSubscribeDialog } from "@/features/events/ui/CalendarSubscribeDialog";
import { MonthCalendar } from "@/features/events/ui/MonthCalendar";
import { OneOffSessionForm } from "@/features/events/ui/OneOffSessionForm";
import type { ScheduleView } from "@/features/events/ui/schedule-preferences";
import {
  parseView,
  storedMonth,
  storedView,
  storeMonth,
  storeView,
} from "@/features/events/ui/schedule-preferences";
import {
  SAVED_VIEW,
  ScheduleHeader,
} from "@/features/events/ui/ScheduleHeader";
import { ScheduleTimeline } from "@/features/events/ui/ScheduleTimeline";
import {
  type ModalState,
  SeriesDialog,
} from "@/features/events/ui/SeriesDialog";
import { useSeriesRequest } from "@/features/events/ui/use-series-request";
import { cn } from "@/lib/cn";

const SAVED_PARAM = "saved";

/** Saved rides its own URL flag so the remembered calendar or timeline survives a visit to it. */
function viewChange(next: string): Record<string, string | null> {
  return next === SAVED_VIEW
    ? { [SAVED_PARAM]: "1" }
    : { view: next, [SAVED_PARAM]: null };
}

/** URL first, then the sticky preference, then the calendar. */
function resolveView(raw: string | null): ScheduleView {
  return parseView(raw) ?? storedView() ?? "calendar";
}

/** URL first, then the tab-scoped position, then the month happening now. */
function resolveMonth(raw: string | null, slug: string): MonthPosition {
  return parseMonthParam(raw) ?? storedMonth(slug) ?? currentMonth(new Date());
}

export function SchedulePage({ slug }: Readonly<{ slug: string }>) {
  const [searchParams, setSearchParams] = useSearchParams();
  const view = resolveView(searchParams.get("view"));
  const month = resolveMonth(searchParams.get("month"), slug);
  const saved = searchParams.get(SAVED_PARAM) === "1";
  const { year, monthIndex0 } = month;

  useEffect(() => {
    storeView(view);
  }, [view]);

  useEffect(() => {
    storeMonth(slug, { year, monthIndex0 });
  }, [slug, year, monthIndex0]);

  function setParams(changes: Record<string, string | null>) {
    setSearchParams(
      (prev) => {
        const next = new URLSearchParams(prev);
        for (const [key, value] of Object.entries(changes)) {
          if (value === null) {
            next.delete(key);
          } else {
            next.set(key, value);
          }
        }
        return next;
      },
      { replace: true },
    );
  }

  const asked = useSeriesRequest();
  const [seriesModal, setSeriesModal] = useState<ModalState>({ open: asked });
  const [oneOffModal, setOneOffModal] = useState<ModalState>({ open: false });
  const [targetDate, setTargetDate] = useState<string | null>(null);
  const [subscribeOpen, setSubscribeOpen] = useState(false);
  const [fromIso] = useState(() => startOfTodayUtc(new Date()));

  const canManage = useIsOrganizer(slug);
  const policy = useContributionPolicy(slug);
  const canStartSeries = canManage || policy.canStartSeries;

  function openSeries(date?: string) {
    setSeriesModal(date !== undefined ? { open: true, date } : { open: true });
    setTargetDate(date ?? null);
  }

  function openOneOff(date?: string) {
    setOneOffModal(date !== undefined ? { open: true, date } : { open: true });
    setTargetDate(date ?? null);
  }

  function closeAndClear() {
    setSeriesModal({ open: false });
    setOneOffModal({ open: false });
    setTargetDate(null);
  }

  function handleNewAction(key: Key) {
    if (key === "series") openSeries();
    if (key === "oneoff") openOneOff();
  }

  const calendarProps = {
    ...(targetDate !== null && { highlightedDate: targetDate }),
  };

  // The timeline holds the controls in its sticky band, the other views leave them at the top.
  const onTimeline = !saved && view === "timeline";

  const header = (
    <ScheduleHeader
      slug={slug}
      canStartSeries={canStartSeries}
      view={saved ? SAVED_VIEW : view}
      onViewChange={(next) => setParams(viewChange(next))}
      onNew={handleNewAction}
      onSubscribe={() => setSubscribeOpen(true)}
    />
  );

  return (
    <section className="flex flex-col gap-4">
      {!onTimeline && <div className={CALENDAR_BLOCK}>{header}</div>}

      {saved && (
        <div className={cn(CALENDAR_BLOCK, "pt-4")}>
          <CommunitySavedSessions slug={slug} />
        </div>
      )}
      {onTimeline && (
        <div className={CALENDAR_BLOCK}>
          <ScheduleTimeline
            slug={slug}
            fromIso={fromIso}
            canManage={canManage}
            header={header}
          />
        </div>
      )}
      {!saved && view === "calendar" && (
        <MonthCalendar
          slug={slug}
          month={month}
          onMonthChange={(next) => setParams({ month: formatMonthParam(next) })}
          canManage={canManage}
          canStartSeries={canStartSeries}
          onCreateSeries={openSeries}
          onCreateOneOff={openOneOff}
          {...calendarProps}
        />
      )}

      <SeriesDialog
        slug={slug}
        canStartSeries={canStartSeries}
        modal={seriesModal}
        onClose={closeAndClear}
      />

      <CalendarSubscribeDialog
        slug={slug}
        isOpen={subscribeOpen}
        onOpenChange={setSubscribeOpen}
      />

      <Dialog
        isOpen={oneOffModal.open}
        onOpenChange={(o) => {
          if (!o) closeAndClear();
        }}
        title="New one-off session"
        size="2xl"
        pinnedFooter
      >
        {() => (
          <OneOffSessionForm
            slug={slug}
            {...(oneOffModal.open && oneOffModal.date !== undefined
              ? { defaultDate: oneOffModal.date }
              : {})}
            onSaved={closeAndClear}
          />
        )}
      </Dialog>
    </section>
  );
}
