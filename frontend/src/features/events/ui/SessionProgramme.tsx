import { type ComponentProps, useRef, useState } from "react";

import { FormError } from "@/components/patterns/FormError";
import { useSectionTypes } from "@/features/events/api/use-section-types";
import { useAddSection } from "@/features/events/api/use-session-structure";
import type { Section } from "@/features/events/domain/section";
import type { SectionType } from "@/features/events/domain/section-type";
import { isHeld, type Session } from "@/features/events/domain/session";
import { RunSheet } from "@/features/events/ui/RunSheet";
import { SectionTypeMenu } from "@/features/events/ui/SectionTypeMenu";
import { SectionTypesGate } from "@/features/events/ui/SectionTypesGate";
import {
  isShapingMode,
  type SessionMode,
} from "@/features/events/ui/session-mode";
import { SessionPart } from "@/features/events/ui/SessionPart";
import { SlotDialog } from "@/features/events/ui/SlotDialog";

interface Props extends Omit<ComponentProps<typeof RunSheet>, "foot"> {
  mode: SessionMode;
  canEditStructure: boolean;
  /** Called once a held session got its first section, so its talks can be recorded. */
  onStarted?: () => void;
}

/** Whether the reader may add to the programme now. A held session without a section has nothing
 *  to guard yet, so it can be filled in without opening it for editing first. */
function canPlan(
  session: Session,
  mode: SessionMode,
  canEditStructure: boolean,
): boolean {
  if (!canEditStructure) return false;
  return (
    isShapingMode(mode) || (isHeld(session) && session.sections.length === 0)
  );
}

/** Whether the programme has something to show or to ask. */
export function programmeShows(
  session: Session,
  mode: SessionMode,
  canEditStructure: boolean,
): boolean {
  return (
    session.sections.length > 0 ||
    mode === "contribute" ||
    canPlan(session, mode, canEditStructure)
  );
}

function talkTypes(sectionTypes: SectionType[]): SectionType[] {
  const presented = sectionTypes.filter((type) => type.expectsPresenter);
  return presented.length > 0 ? presented : sectionTypes;
}

function newestSection(session: Session): Section | null {
  return session.sections.reduce<Section | null>(
    (newest, section) =>
      newest === null || section.id > newest.id ? section : newest,
    null,
  );
}

function PlanActions({
  empty,
  isPending,
  onPick,
}: Readonly<{
  empty: boolean;
  isPending: boolean;
  onPick: (type: SectionType, withTalk: boolean) => void;
}>) {
  const sectionTypes = useSectionTypes();
  return (
    <SectionTypesGate sectionTypes={sectionTypes}>
      {(loaded) =>
        loaded.length === 0 ? (
          <p className="text-muted-foreground text-sm">
            No section types yet. A talk needs one to belong to.
          </p>
        ) : (
          <div className="flex flex-wrap items-center gap-2">
            {empty && (
              <SectionTypeMenu
                label="Add a talk"
                variant="primary"
                sectionTypes={talkTypes(loaded)}
                isDisabled={isPending}
                onPick={(type) => onPick(type, true)}
              />
            )}
            <SectionTypeMenu
              label="Add a section"
              variant="secondary"
              sectionTypes={loaded}
              isDisabled={isPending}
              onPick={(type) => onPick(type, false)}
            />
          </div>
        )
      }
    </SectionTypesGate>
  );
}

/** What a session holds, and where whoever may plan it adds the first talk and every section. */
export function SessionProgramme({
  canEditStructure,
  onStarted,
  ...sheet
}: Readonly<Props>) {
  const { slug, session, mode, canQueueTopics = false } = sheet;
  const add = useAddSection(slug, session.id);
  const [talkIn, setTalkIn] = useState<Section | null>(null);
  const [asking, setAsking] = useState(false);
  const programme = useRef<HTMLDivElement>(null);
  const empty = session.sections.length === 0;

  function start(type: SectionType, withTalk: boolean) {
    add.mutate(
      { sectionTypeId: type.id, title: null, durationMinutes: null },
      {
        onSuccess: (planned) => {
          if (isHeld(session)) onStarted?.();
          if (!withTalk) return;
          // The button that asked is gone by the time the form closes and gives focus back.
          programme.current?.focus({ preventScroll: true });
          setTalkIn(newestSection(planned));
          setAsking(true);
        },
      },
    );
  }

  const planning = canPlan(session, mode, canEditStructure) && (
    <div className="flex flex-col gap-3">
      <PlanActions empty={empty} isPending={add.isPending} onPick={start} />
      <FormError error={add.error} />
    </div>
  );

  return (
    <div
      ref={programme}
      role="group"
      aria-label="Programme"
      tabIndex={-1}
      className="outline-none"
    >
      {empty ? (
        <SessionPart title="Programme">
          <p className="text-muted-foreground mb-5 text-base">
            {isHeld(session)
              ? "No talk was recorded."
              : "No talk is planned yet."}
          </p>
          {planning}
        </SessionPart>
      ) : (
        <RunSheet {...sheet} foot={planning} />
      )}
      {talkIn !== null && (
        <SlotDialog
          mode={isHeld(session) ? "record" : "add"}
          slug={slug}
          session={session}
          section={talkIn}
          canQueueTopics={canQueueTopics}
          isOpen={asking}
          onOpenChange={setAsking}
        />
      )}
    </div>
  );
}
