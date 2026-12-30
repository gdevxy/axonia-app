import { GripVertical } from "lucide-react";
import { type ReactNode, useMemo } from "react";

import { SortableList } from "@/components/ui/SortableList";
import { useReorderSlots } from "@/features/events/api/use-slot-sign-up";
import { sectionRunMinutes } from "@/features/events/domain/run-sheet";
import type { Section } from "@/features/events/domain/section";
import {
  isRoundTable,
  sectionAccentColor,
} from "@/features/events/domain/section";
import type { Session } from "@/features/events/domain/session";
import type { Slot } from "@/features/events/domain/slot";
import { AddToSectionForm } from "@/features/events/ui/AddToSectionForm";
import { BudgetBar } from "@/features/events/ui/BudgetBar";
import { EmptySection } from "@/features/events/ui/EmptySection";
import {
  isShapingMode,
  type SessionMode,
} from "@/features/events/ui/session-mode";
import { SlotRow } from "@/features/events/ui/SlotRow";
import { useUsers } from "@/features/identity/api/use-users";

interface Props {
  slug: string;
  session: Session;
  section: Section;
  canManage?: boolean;
  canManageSchedule?: boolean;
  canQueueTopics?: boolean;
  mode?: SessionMode;
  renderSlotActions?: (
    slot: Slot,
    section: Section,
    session: Session,
  ) => ReactNode;
}

function sectionHeading(section: Section): string {
  const sectionType = section.sectionType ?? "Section";
  return section.title ? `${sectionType}: ${section.title}` : sectionType;
}

/** Whether a section's duration is a real budget to hold slots to, rather than its own length. */
function hasBudget(section: Section): boolean {
  return section.durationMinutes !== null && !isRoundTable(section);
}

/**
 * What a section says about its own time, in the two registers it has.
 *
 * A budget is a guardrail on an edit, so it is stated while the structure can still be shaped and
 * silent once it cannot: on a held session being read, the section simply says how long it ran. A
 * round table has no guardrail to state - its duration is not a cap on something else, so it is
 * always read as plain minutes, never as a ratio against itself.
 */
function meterLabel(section: Section, shaping: boolean): string | null {
  const used = sectionRunMinutes(section);
  if (shaping && hasBudget(section)) {
    return `${used} / ${section.durationMinutes} min`;
  }
  return used === 0 ? null : `${used} min`;
}

/** The meter itself, present only while the budget it guards is both real and still shapeable. */
function SectionMeter({
  section,
  shaping,
}: Readonly<{ section: Section; shaping: boolean }>) {
  if (!shaping || !hasBudget(section)) {
    return null;
  }
  return (
    <BudgetBar
      usedMinutes={sectionRunMinutes(section)}
      budgetMinutes={section.durationMinutes}
      className="[&>p]:sr-only"
      accent={sectionAccentColor(section)}
    />
  );
}

/** Whether an organizer shaping the session may drag its slots into another order. */
function isSortable(
  shaping: boolean,
  canManage: boolean,
  section: Section,
): boolean {
  return shaping && canManage && section.slots.length > 1;
}

export function SectionBlock({
  slug,
  session,
  section,
  canManage = false,
  canManageSchedule = false,
  canQueueTopics = false,
  mode = "contribute",
  renderSlotActions,
}: Readonly<Props>) {
  const reorder = useReorderSlots(slug, session.id, section.id);
  const ids = section.slots.map((s) => String(s.id));
  const shaping = isShapingMode(mode);
  const sortable = isSortable(shaping, canManage, section);

  const directoryIds = useMemo(
    () => Array.from(new Set(section.slots.flatMap((s) => s.presenterUserIds))),
    [section.slots],
  );
  const users = useUsers(directoryIds).data ?? {};

  function renderRow(slot: Slot) {
    return (
      <SlotRow
        slug={slug}
        session={session}
        section={section}
        slot={slot}
        mode={mode}
        canManage={canManage}
        canManageSchedule={canManageSchedule}
        users={users}
        {...(renderSlotActions
          ? { actions: renderSlotActions(slot, section, session) }
          : {})}
      />
    );
  }

  function renderSlotList() {
    if (!sortable) {
      return (
        <ul className="flex flex-col">
          {section.slots.map((slot) => (
            <li key={slot.id}>{renderRow(slot)}</li>
          ))}
        </ul>
      );
    }
    return (
      <SortableList
        ids={ids}
        onReorder={(next) => reorder.mutate(next.map(Number))}
      >
        {(id, handle) => {
          const slot = section.slots.find((s) => String(s.id) === id);
          if (!slot) {
            return null;
          }
          return (
            <div className="relative">
              <button
                type="button"
                aria-label={`Move talk ${ids.indexOf(id) + 1}`}
                className="text-muted-foreground hover:text-foreground focus-visible:ring-focus-ring absolute top-4 -left-6 grid h-9 w-6 cursor-grab touch-none place-items-center rounded-md opacity-60 outline-none hover:opacity-100 focus-visible:opacity-100 focus-visible:ring-2 max-sm:-left-5 max-sm:w-5"
                {...handle}
              >
                <GripVertical aria-hidden size={16} />
              </button>
              {renderRow(slot)}
            </div>
          );
        }}
      </SortableList>
    );
  }

  return (
    <section className="flex flex-col gap-4">
      <h2 className="font-display text-foreground flex flex-wrap items-center justify-between gap-x-4 text-xl font-semibold tracking-[-0.02em] sm:min-h-12">
        <span className="min-w-0 break-words">{sectionHeading(section)}</span>
        <span className="text-muted-foreground shrink-0 font-sans text-sm font-medium tracking-normal tabular-nums">
          {meterLabel(section, shaping)}
        </span>
      </h2>
      <SectionMeter section={section} shaping={shaping} />
      {isRoundTable(section) ? (
        <EmptySection section={section} shaping={shaping} />
      ) : (
        // The sortable list draws its own `ul`, so the gap between talks is set on it from here.
        <div className="[&>ul]:gap-4">{renderSlotList()}</div>
      )}
      {shaping && (
        <AddToSectionForm
          slug={slug}
          session={session}
          section={section}
          canQueueTopics={canQueueTopics}
          mode={mode}
        />
      )}
    </section>
  );
}
