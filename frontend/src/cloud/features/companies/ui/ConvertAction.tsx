import { useRef } from "react";

import { Button } from "@/components/ui/Button";

import type { CommunityConversion, OnFailure } from "../api/use-conversion";
import {
  arrivedLast,
  MembersChangedError,
  OutcomeUnknownError,
  removedFrom,
  requestOf,
  type Roster,
} from "../domain/conversion";
import { conversionErrorMessage } from "./company-errors";

/** How many come along, and how many are marked to stay behind. */
function summaryOf(roster: Roster): string {
  const removed = removedFrom(roster).length;
  const staying = roster.members.length - removed;
  const along = `${String(staying)} ${staying === 1 ? "comes" : "come"} along`;
  return removed === 0 ? along : `${along}, ${String(removed)} to remove`;
}

/** Holds from the press itself: a second one can come before the first has drawn anything. */
function useOneAtATime() {
  const isUnderWay = useRef(false);
  return (
    attempt: (options: OnFailure) => void,
    onFailure: OnFailure["onError"],
  ) => {
    if (isUnderWay.current) return;
    isUnderWay.current = true;
    attempt({
      onError: (error) => {
        isUnderWay.current = false;
        onFailure(error);
      },
    });
  };
}

/** The button that converts, and what came of it where it did not. */
export function ConvertAction({
  companyName,
  roster,
  conversion,
  onMembersChanged,
}: Readonly<{
  companyName: string;
  roster: Roster;
  conversion: CommunityConversion;
  onMembersChanged: (error: MembersChangedError) => void;
}>) {
  const { error, isPending, isInDoubt, convert, lookAgain } = conversion;
  const button = useRef<HTMLButtonElement>(null);
  const attempt = useOneAtATime();
  const message = isInDoubt
    ? "The outcome is unknown."
    : error && conversionErrorMessage(error, arrivedLast(roster));
  const look = () =>
    attempt(lookAgain, (failure) => {
      if (!(failure instanceof OutcomeUnknownError)) button.current?.focus();
    });
  const press = () =>
    attempt(
      (options) => convert({ companyName, ...requestOf(roster) }, options),
      (failure) => {
        if (failure instanceof MembersChangedError) onMembersChanged(failure);
      },
    );

  return (
    <div className="bg-background border-border sticky bottom-0 z-10 -mx-4 flex flex-col gap-3 self-start border-t px-4 pt-4 pb-[max(1rem,env(safe-area-inset-bottom))] max-lg:w-[calc(100%+2rem)] md:-mx-6 md:px-6 md:max-lg:w-[calc(100%+3rem)] lg:top-10 lg:bottom-auto lg:mx-0 lg:px-0 lg:pt-6">
      {message !== null && (
        <div className="flex items-center justify-between gap-4">
          <p role="alert" className="text-danger-ink text-sm text-balance">
            {message}
          </p>
          {isInDoubt && (
            <Button
              variant="outline"
              isPending={isPending}
              onPress={look}
              className="shrink-0"
            >
              Look again
            </Button>
          )}
        </div>
      )}
      <div className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-4 gap-y-3 lg:grid-cols-[auto_minmax(0,1fr)]">
        <p className="text-foreground text-base font-medium lg:col-span-2">
          {summaryOf(roster)}
        </p>
        <p className="text-muted-foreground text-sm lg:order-last">
          Cannot be undone
        </p>
        <Button
          ref={button}
          size="lg"
          isPending={isPending}
          isDisabled={companyName === ""}
          onPress={press}
          className="max-lg:col-span-2"
        >
          Make it a company space
        </Button>
      </div>
    </div>
  );
}
