import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { TalkRow } from "@/features/community/ui/home/TalkRow";
import { usePresentSlot } from "@/features/events/api/use-slot-sign-up";
import type { Session } from "@/features/events/domain/session";
import type { Talk } from "@/features/events/domain/talk-strands";
import { eventsErrorMessage } from "@/features/events/events-errors";
import { AddPresenterPopover } from "@/features/events/ui/AddPresenterPopover";

/** A place nobody took yet: taken in one press, or filled with somebody else by whoever may. */
export function FreePlace({
  slug,
  session,
  talk: { slot, section },
  canFill,
  onTaken,
}: Readonly<{
  slug: string;
  session: Session;
  talk: Talk;
  canFill: boolean;
  onTaken: (slotId: number) => void;
}>) {
  const take = usePresentSlot(slug, session.id, section.id, slot.id);
  const [filling, setFilling] = useState(false);
  const name = slot.title ?? "Free place";

  return (
    <TalkRow
      title={
        slot.title ?? (
          <span className="text-muted-foreground font-medium">Free place</span>
        )
      }
      action={
        <span className="relative flex shrink-0 flex-row-reverse items-center gap-1 self-start md:flex-row md:self-center">
          {canFill && (
            <Button
              variant="ghost"
              aria-label={`Fill it: ${name}`}
              aria-expanded={filling}
              onPress={() => setFilling((open) => !open)}
            >
              Fill it
            </Button>
          )}
          <Button
            variant="secondary"
            aria-label={`Take it: ${name}`}
            isPending={take.isPending}
            onPress={() =>
              take.mutate(undefined, { onSuccess: () => onTaken(slot.id) })
            }
          >
            Take it
          </Button>
          {filling && (
            <span className="absolute top-3 left-0 z-20 w-64 md:right-0 md:left-auto">
              <AddPresenterPopover
                slug={slug}
                sessionId={session.id}
                sectionId={section.id}
                slotId={slot.id}
                presenterUserIds={slot.presenterUserIds}
                alreadyPresenting={false}
                canPickOthers
                onClose={() => setFilling(false)}
              />
            </span>
          )}
        </span>
      }
    >
      <span className="text-muted-foreground text-sm tabular-nums">
        {slot.title === null ? "" : "No speaker yet, "}
        {slot.durationMinutes} min
      </span>
      {take.isError && (
        <p role="alert" className="text-danger-ink mt-1 text-sm">
          {eventsErrorMessage(take.error)}
        </p>
      )}
    </TalkRow>
  );
}
