import type { ComponentProps, ReactNode } from "react";

import type { Section } from "@/features/events/domain/section";
import type { Session } from "@/features/events/domain/session";
import type { Slot } from "@/features/events/domain/slot";
import { isOpen } from "@/features/events/domain/slot";
import { PresenterStack } from "@/features/events/ui/PresenterStack";
import { RemoveSlotPopover } from "@/features/events/ui/RemoveSlotPopover";
import {
  isShapingMode,
  type SessionMode,
} from "@/features/events/ui/session-mode";
import { SlotActions } from "@/features/events/ui/SlotActions";
import { SlotBody } from "@/features/events/ui/SlotBody";
import { SlotDialog } from "@/features/events/ui/SlotDialog";
import { SlotMeta } from "@/features/events/ui/SlotMeta";
import { presenterByline } from "@/features/events/ui/SlotPresenter";
import { useSlotRow } from "@/features/events/ui/use-slot-row";
import type { User } from "@/features/identity/domain/user";
import { cn } from "@/lib/cn";

interface Props {
  slug: string;
  session: Session;
  section: Section;
  slot: Slot;
  actions?: ReactNode;
  mode?: SessionMode;
  canManage?: boolean;
  canManageSchedule?: boolean;
  users?: Record<string, User>;
}

/** The slot's own title always wins; whether it has presenters yet is irrelevant to what it's
 * called. Only a slot that was never given one falls back to "Free place". */
function slotTitle(slot: Slot): string {
  return slot.title ?? "Free place";
}

/**
 * The immutable snapshot of what this slot was, taken when a resource is captured against it:
 * the title, and nothing else. It deliberately carries no presenter suffix and therefore no
 * separator - a label of the form `"<title> - <presenters>"` cannot be parsed back, because a
 * title like "Kafka - the good parts" contains the separator itself and would be truncated on
 * display. Who presented is already on the card, as the artifact's contributor.
 */
function provenanceLabel(slot: Slot): string {
  return slot.title ?? "Talk";
}

/** What a captured resource defaults to when nobody names it: the slot's own title, or - for
 *  an open slot - the session's, so a backfilled recording is never left called nothing. */
function slotDefaultTitle(slot: Slot, session: Session): string {
  return slot.title ?? session.displayTitle;
}

interface SlotHeadingProps {
  slot: Slot;
  shaping: boolean;
  canManageSlot: boolean;
  removePending: boolean;
  onEdit: () => void;
  onRemove: () => void;
}

/** The talk's title, large, with the two controls of whoever may change it. */
function SlotHeading({
  slot,
  shaping,
  canManageSlot,
  removePending,
  onEdit,
  onRemove,
}: Readonly<SlotHeadingProps>) {
  return (
    <div className="flex items-start gap-3">
      <h3
        className={cn(
          "font-display min-w-0 flex-1 text-2xl leading-tight font-semibold tracking-[-0.022em] text-balance break-words",
          slot.title === null ? "text-muted-foreground" : "text-foreground",
        )}
      >
        {slotTitle(slot)}
      </h3>
      {shaping && (
        <SlotActions
          canManageSlot={canManageSlot}
          removePending={removePending}
          onEdit={onEdit}
          onRemove={onRemove}
        />
      )}
    </div>
  );
}

/** Who gives the talk and how long it takes. */
function SlotFacts(props: Readonly<ComponentProps<typeof PresenterStack>>) {
  const { slot, users } = props;
  const byline =
    presenterByline(slot.presenterUserIds, users) ?? "No speaker yet";
  return (
    <div className="text-muted-foreground flex flex-wrap items-center gap-x-3 gap-y-1.5 text-base @max-md:relative">
      <PresenterStack {...props} />
      <span className="min-w-0 break-words">{byline}</span>
      <span className="tabular-nums">{slot.durationMinutes} min</span>
    </div>
  );
}

export function SlotRow({
  slug,
  session,
  section,
  slot,
  actions,
  mode = "contribute",
  canManage = false,
  canManageSchedule = false,
  users = {},
}: Readonly<Props>) {
  const {
    remove,
    editing,
    setEditing,
    removing,
    setRemoving,
    leaving,
    errorMessage,
    isPresenter,
    openEditing,
    beginRemove,
  } = useSlotRow(slug, session.id, section.id, slot);

  const capture = mode === "capture";
  const shaping = isShapingMode(mode);

  return (
    <div
      className={cn(
        "group @container relative rounded-2xl border p-5 max-sm:p-4",
        "bg-[color-mix(in_srgb,var(--accent)_7%,var(--surface))]",
        "border-[color-mix(in_srgb,var(--accent)_28%,var(--border))]",
        isOpen(slot) && "border-dashed",
        "motion-safe:animate-[slot-in_220ms_var(--ease-standard,ease-out)]",
        // Raise the hovered/focused row above later sibling rows so the presenter
        // hover card is not overpainted by the next slot: every row is positioned,
        // so without this the following (later-in-DOM) one paints over this one.
        "focus-within:z-10 hover:z-10",
        leaving &&
          "overflow-hidden motion-safe:animate-[slot-collapse_200ms_var(--ease-standard,ease-out)_forwards]",
      )}
    >
      <div className="flex min-w-0 flex-col gap-3">
        <SlotHeading
          slot={slot}
          shaping={shaping}
          canManageSlot={isPresenter || canManageSchedule}
          removePending={remove.isPending}
          onEdit={openEditing}
          onRemove={() => setRemoving(true)}
        />
        <SlotFacts
          slug={slug}
          sessionId={session.id}
          sectionId={section.id}
          slot={slot}
          users={users}
          canManageSchedule={canManageSchedule}
          interactive={mode !== "readonly"}
        />

        <SlotMeta slot={slot} />

        <SlotBody
          slug={slug}
          session={session}
          slot={slot}
          canManage={canManage}
          canAdd={shaping ? canManageSchedule : capture}
          provenanceLabel={provenanceLabel(slot)}
          defaultTitle={slotDefaultTitle(slot, session)}
          presenterUserIds={slot.presenterUserIds}
          actions={actions}
        />
        {errorMessage && (
          <p role="alert" className="text-danger-ink text-sm">
            {errorMessage}
          </p>
        )}
      </div>

      <SlotDialog
        mode="edit"
        slug={slug}
        session={session}
        section={section}
        slot={slot}
        isOpen={editing}
        onOpenChange={setEditing}
      />

      <RemoveSlotPopover
        slotLabel={slotTitle(slot)}
        isOpen={removing}
        isPending={remove.isPending}
        onConfirm={beginRemove}
        onOpenChange={setRemoving}
      />
    </div>
  );
}
