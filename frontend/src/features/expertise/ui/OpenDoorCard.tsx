import type { CSSProperties } from "react";
import { Button } from "react-aria-components";

import { MemberFacepile } from "@/components/patterns/MemberFacepile";
import type { OpenArea } from "@/features/expertise/domain/expertise";
import { userHue } from "@/lib/user-hue";

const MAX_FACES = 4;

function peopleCount(count: number): string {
  return count === 1 ? "1 person" : `${count} people`;
}

/** One area on the shelf: its name, the ringed faces open on it, and how many they are. */
export function OpenDoorCard({
  area,
  isNew,
  style,
  onOpen,
}: Readonly<{
  area: OpenArea;
  isNew: boolean;
  /** The colour of the subject the area belongs to. */
  style: CSSProperties;
  onOpen: () => void;
}>) {
  const count = peopleCount(area.people.length);
  return (
    <Button
      onPress={onOpen}
      style={style}
      aria-label={`${area.canonicalTag}, ${count} open to questions${isNew ? ", new" : ""}`}
      className="woven-card woven-card-live data-[focus-visible]:ring-focus-ring flex w-full min-w-0 cursor-pointer flex-col items-start gap-3 px-5 py-4 text-left outline-none data-[focus-visible]:ring-2"
    >
      <span className="font-display text-foreground max-w-full text-xl font-semibold tracking-[-0.02em] break-words">
        {area.canonicalTag}
      </span>
      <MemberFacepile
        members={area.people.map((person) => ({
          id: person.userId,
          name: person.displayName ?? person.userId,
          hue: userHue(person.userId),
          src: person.avatarUrl,
        }))}
        max={MAX_FACES}
        size="size-9 text-xs"
        open
      />
      <span className="flex w-full flex-wrap items-center justify-between gap-x-2 gap-y-1">
        <span className="text-muted-foreground text-sm">{count}</span>
        {isNew && (
          <span className="text-primary-ink-strong inline-flex shrink-0 items-center gap-1.5 text-sm font-medium">
            <span
              aria-hidden="true"
              className="bg-focus-ring ring-primary/15 size-1.5 rounded-full ring-3"
            />
            New
          </span>
        )}
      </span>
    </Button>
  );
}
