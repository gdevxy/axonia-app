import { useMemo } from "react";

import { MemberFacepile } from "@/components/patterns/MemberFacepile";
import { MorphPart } from "@/components/patterns/morph/MorphPart";
import { Skeleton } from "@/components/ui/Skeleton";
import type { LobbyItem } from "@/features/community/domain/lobby";
import { accentVariables } from "@/features/community/ui/community-accent";
import { LiveDot, LobbyArt } from "@/features/community/ui/lobby/lobby-art";
import {
  kindLine,
  nextSessionLine,
} from "@/features/community/ui/lobby/lobby-copy";
import { useLobbyMorphId } from "@/features/community/ui/lobby/lobby-morph";
import { LobbyCardFace } from "@/features/community/ui/lobby/LobbyCardFace";
import { LobbyJoinButton } from "@/features/community/ui/lobby/LobbyJoinButton";
import type { LobbyFaces } from "@/features/community/ui/lobby/use-lobby-faces";
import { MembershipChip } from "@/features/community/ui/MembershipChip";
import { plural } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";

const CARD_FACES = 4;

function Facts({
  item,
  faces,
}: Readonly<{ item: LobbyItem; faces: LobbyFaces }>) {
  const now = useNow();
  return (
    <div className="flex flex-1 flex-col pt-1.5">
      <p className="text-muted-foreground line-clamp-2 text-sm">
        {nextSessionLine(item, now)}
      </p>
      <div className="mt-auto flex min-h-14 items-center gap-3 pt-3">
        <MemberFacepile
          members={faces(item, CARD_FACES)}
          max={CARD_FACES}
          size="size-7 text-xs"
          ground="page"
        />
        <span className="text-muted-foreground text-xs">
          {plural(item.memberCount, "member")}
        </span>
        {item.role === null && (
          <span className="relative z-10 ml-auto">
            <LobbyJoinButton slug={item.slug} />
          </span>
        )}
      </div>
    </div>
  );
}

export function LobbyCard({
  item,
  faces,
  onOpenThreshold,
  showRole = false,
  place,
}: Readonly<{
  item: LobbyItem;
  faces: LobbyFaces;
  onOpenThreshold: (item: LobbyItem) => void;
  showRole?: boolean;
  /** Where the card sits in the lobby, which decides whether it wears the community's morph. */
  place?: { list: string; index: number };
}>) {
  const surface = useMemo(
    () => (place === undefined ? null : { kind: "card" as const, ...place }),
    [place],
  );
  // React keeps a <ViewTransition> on record under its name until it unmounts, so the parts are
  // keyed by whether they wear one: dropped in place, the name would count as worn twice.
  const morph = useLobbyMorphId(item.slug, surface);
  const worn = morph === undefined ? "unnamed" : "named";
  return (
    <article
      aria-label={item.name}
      style={accentVariables(item)}
      className="group has-[:focus-visible]:ring-focus-ring has-[:focus-visible]:ring-offset-background relative flex h-full flex-col rounded-lg has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-offset-8"
    >
      <div className="relative isolate aspect-[16/10] overflow-hidden rounded-lg">
        <MorphPart key={worn} part="banner" id={morph}>
          <LobbyArt
            item={item}
            className="transition-transform duration-700 ease-out motion-safe:group-hover:scale-105 motion-safe:group-has-[:focus-visible]:scale-105"
          />
        </MorphPart>
        {showRole && item.role !== null && (
          <span className="absolute top-3 left-3">
            <MembershipChip role={item.role} />
          </span>
        )}
      </div>
      <span className="text-muted-foreground mt-4 flex items-center gap-2 text-xs">
        {kindLine(item)}
        {item.nextSessionThisWeek && <LiveDot />}
      </span>
      <MorphPart key={worn} part="name" id={morph}>
        <span className="font-display text-foreground line-clamp-2 text-xl leading-tight font-semibold tracking-[-0.025em] decoration-2 underline-offset-4 group-hover:underline">
          {item.name}
        </span>
      </MorphPart>
      <Facts item={item} faces={faces} />
      <LobbyCardFace
        item={item}
        surface={surface}
        onOpenThreshold={onOpenThreshold}
      />
    </article>
  );
}

/** A card still loading, the shape of the card to come. */
export function LobbyCardSkeleton() {
  return (
    <div className="flex flex-col">
      <Skeleton className="aspect-[16/10] w-full rounded-lg" />
      <div className="flex h-36 flex-col gap-2 pt-4">
        <Skeleton className="h-4 w-20" />
        <Skeleton className="h-6 w-3/4" />
        <Skeleton className="mt-auto h-7 w-28" />
      </div>
    </div>
  );
}
