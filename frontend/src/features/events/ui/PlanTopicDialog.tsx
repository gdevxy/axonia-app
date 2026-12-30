import { useState } from "react";
import { useNavigate } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { notify } from "@/components/ui/notice-queue";
import { SegmentedControl } from "@/components/ui/SegmentedControl";
import { Select } from "@/components/ui/Select";
import {
  usePresentFromBacklog,
  useQueueTopic,
} from "@/features/events/api/use-backlog-pull";
import { useSchedule } from "@/features/events/api/use-schedule";
import {
  addDaysIso,
  HORIZON_STEP_DAYS,
  startOfTodayUtc,
} from "@/features/events/domain/schedule-window";
import {
  type OpenSection,
  sectionsAhead,
} from "@/features/events/domain/sections-ahead";
import type { Topic } from "@/features/events/domain/topic";
import {
  DEFAULT_MINUTES,
  firstError,
  modeOptions,
  type SlotMode,
} from "@/features/events/ui/slot-dialog-helpers";
import { SlotFormTail } from "@/features/events/ui/SlotFormTail";
import { dayInZone } from "@/lib/day-in-zone";
import { failedToLoad } from "@/lib/failed-to-load";
import { useNow } from "@/lib/use-wake-at";

interface FormProps {
  slug: string;
  topic: Topic;
  canLeaveOpen: boolean;
  onDone: () => void;
}

const dayOf = ({ at, seriesTimeZone }: OpenSection) =>
  dayInZone(at, seriesTimeZone, "en-GB", {
    weekday: "long",
    day: "numeric",
    month: "long",
  });

const shortDayOf = ({ at, seriesTimeZone }: OpenSection) =>
  dayInZone(at, seriesTimeZone, "en-GB", {
    weekday: "short",
    day: "numeric",
    month: "short",
  });

function labelOf(place: OpenSection): string {
  const { sessionName, section } = place;
  return `${shortDayOf(place)}, ${sessionName}, ${section.title ?? section.sectionType}`;
}

function PlaceForm({
  slug,
  topic,
  canLeaveOpen,
  onDone,
  places,
}: Readonly<FormProps & { places: readonly [OpenSection, ...OpenSection[]] }>) {
  const navigate = useNavigate();
  const [sectionId, setSectionId] = useState(places[0].section.id);
  const [mode, setMode] = useState<SlotMode>("present");
  const [minutes, setMinutes] = useState(DEFAULT_MINUTES);
  const place =
    places.find(({ section }) => section.id === sectionId) ?? places[0];
  const { sessionId, section } = place;
  const present = usePresentFromBacklog(slug, sessionId, section.id);
  const queue = useQueueTopic(slug, sessionId, section.id);

  function plan() {
    (mode === "open" ? queue : present).mutate(
      {
        title: topic.title,
        topicId: topic.id,
        durationMinutes: minutes,
        notes: topic.description,
      },
      {
        onSuccess: () => {
          notify(`${topic.title} is planned for ${dayOf(place)}`, {
            label: "Open the session",
            onPress: () =>
              void navigate(`/communities/${slug}/sessions/${sessionId}`),
          });
          onDone();
        },
      },
    );
  }

  return (
    <div className="flex flex-col gap-5">
      <Select
        label="Session"
        value={section.id}
        options={places.map((one) => ({
          id: one.section.id,
          label: labelOf(one),
        }))}
        onChange={setSectionId}
      />
      {canLeaveOpen && (
        <SegmentedControl
          label="Who gives it"
          value={mode}
          options={modeOptions(topic)}
          onChange={(value) => setMode(value as SlotMode)}
        />
      )}
      <SlotFormTail
        minutes={minutes}
        onMinutesChange={setMinutes}
        section={section}
        onCancel={onDone}
        onSubmit={plan}
        submitLabel="Plan it"
        submitDisabled={present.isPending || queue.isPending}
        submitWaiting={present.isPending || queue.isPending}
        error={firstError(present, queue)}
      />
    </div>
  );
}

function PlanForm(props: Readonly<FormProps>) {
  const now = useNow();
  const [from] = useState(() => startOfTodayUtc(now));
  const schedule = useSchedule(
    props.slug,
    from,
    addDaysIso(from, HORIZON_STEP_DAYS),
  );
  if (failedToLoad(schedule)) {
    return (
      <LoadFailed
        inline
        message="Could not load the sessions."
        query={schedule}
      />
    );
  }
  if (schedule.data === undefined) {
    return <p className="text-muted-foreground">Loading the sessions…</p>;
  }
  const [first, ...others] = sectionsAhead(schedule.data, now);
  if (first === undefined) {
    return (
      <p className="text-muted-foreground text-base">
        No session in the next three months is open for talks yet.
      </p>
    );
  }
  return <PlaceForm {...props} places={[first, ...others]} />;
}

/** Puts an idea on a session ahead: given by whoever plans it, or left free for somebody else. */
export function PlanTopicDialog({
  slug,
  topic,
  canLeaveOpen,
}: Readonly<Omit<FormProps, "onDone">>) {
  const [isOpen, setIsOpen] = useState(false);
  return (
    <>
      <Button
        variant="outline"
        aria-label={`Plan ${topic.title}`}
        onPress={() => setIsOpen(true)}
      >
        Plan it
      </Button>
      <Dialog isOpen={isOpen} onOpenChange={setIsOpen} title={topic.title}>
        <PlanForm
          slug={slug}
          topic={topic}
          canLeaveOpen={canLeaveOpen}
          onDone={() => setIsOpen(false)}
        />
      </Dialog>
    </>
  );
}
