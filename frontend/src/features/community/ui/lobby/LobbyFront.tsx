import { Fragment, type ReactNode } from "react";
import { Link } from "react-router-dom";

import { StrandLabels } from "@/components/nerve/StrandLabels";
import type { LobbyItem } from "@/features/community/domain/lobby";
import {
  comingUp,
  frontTitle,
  nextSessionLine,
} from "@/features/community/ui/lobby/lobby-copy";
import { RingRoom, StrandRoom } from "@/features/community/ui/lobby/StrandRoom";
import type { OrganizationNerve } from "@/features/community/ui/lobby/use-organization-nerve";
import type { WovenStrand } from "@/features/strands/domain/rhythm";
import { cn } from "@/lib/cn";
import { plural } from "@/lib/plural";
import { useMediaQuery } from "@/lib/use-media-query";
import { useNow } from "@/lib/use-wake-at";

/** Where the strand of the communities that share one leads: to the shelves that list them all. */
export const SHELVES_ID = "communities";

const labelOf = ({ name, slug, sessions, folded }: WovenStrand) => ({
  name,
  detail: plural(sessions, "session"),
  to: folded > 1 ? `#${SHELVES_ID}` : `/communities/${slug}`,
});

/** Ends the words a gap before `wordsEnd`, where the ring beside them starts. */
const BESIDE_THE_RING = "lg:max-w-[calc(5vw+min(36rem,38vw)-2rem)]";

/** Lets a sentence break after its commas only. */
function CommaLines({ text }: Readonly<{ text: string }>) {
  return text.split(/(?<=,) /).map((part, index) => (
    <Fragment key={part}>
      {index > 0 && " "}
      <span className="whitespace-nowrap">{part}</span>
    </Fragment>
  ));
}

function ComingUp({ items }: Readonly<{ items: readonly LobbyItem[] }>) {
  const now = useNow();
  const item = comingUp(items);
  if (item === undefined) return null;
  return (
    <p className="text-muted-foreground mt-4 max-w-[52ch] wrap-anywhere">
      Coming up in{" "}
      <Link
        to={`/communities/${item.slug}`}
        className="text-foreground focus-visible:ring-focus-ring rounded-sm font-semibold underline decoration-1 underline-offset-4 outline-none focus-visible:ring-2"
      >
        {item.name}
      </Link>
      : {nextSessionLine(item, now)}
    </p>
  );
}

function FrontWords({
  strands,
  isRing,
  children,
}: Readonly<
  Pick<OrganizationNerve, "strands" | "isRing"> & { children: ReactNode }
>) {
  return (
    <div className={cn(isRing && BESIDE_THE_RING)}>
      <h1
        className={cn(
          "font-display text-foreground text-[clamp(1.75rem,9.7vw,2.5rem)] leading-[1.02] font-semibold tracking-[-0.04em] text-balance md:text-[3.75rem]",
          isRing
            ? "lg:text-[min(3.75rem,4.5vw)]"
            : "lg:text-[3.25rem] xl:text-[3.75rem]",
        )}
      >
        <CommaLines text={frontTitle(strands)} />
      </h1>
      {children}
    </div>
  );
}

/**
 * The organization as one nerve, a strand per community with its name at the end of it, over what
 * it adds up to. It ends short of the window, so the first cards show at its foot. `folded` keeps the title and the tools alone, for a search that needs the room.
 */
export function LobbyFront({
  nerve,
  items,
  folded,
  tools,
}: Readonly<{
  nerve: OrganizationNerve;
  items: readonly LobbyItem[];
  folded: boolean;
  tools: ReactNode;
}>) {
  const { strands, isRing, pointAt, room, makeRoom } = nerve;
  const isBeside = useMediaQuery("(min-width: 1024px)");
  const spread = !folded && strands !== undefined && strands.length > 0;
  return (
    <header
      className={cn(
        "group/front flex grid-cols-1 flex-col gap-x-10 gap-y-6 lg:grid lg:grid-cols-[minmax(0,1fr)_auto] lg:items-start",
        spread &&
          "min-h-[calc(100dvh-20rem)] has-data-listed:min-h-0! lg:min-h-[calc(100dvh-18.25rem)] lg:grid-rows-[auto_minmax(0,1fr)]",
      )}
    >
      <FrontWords strands={strands} isRing={isRing}>
        {!folded && <ComingUp items={items} />}
      </FrontWords>
      {spread && <StrandRoom onMeasure={makeRoom} />}
      {isRing && !isBeside && <RingRoom onMeasure={makeRoom} />}
      {tools}
      {spread && (
        <StrandLabels
          label="Communities by sessions held"
          strands={strands.map(labelOf)}
          {...(room !== null && { floor: room.bottom })}
          onPoint={pointAt}
        />
      )}
    </header>
  );
}
