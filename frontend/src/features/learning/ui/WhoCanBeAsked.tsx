import { Plus } from "lucide-react";
import { Link } from "react-router-dom";

import { MemberFacepile } from "@/components/patterns/MemberFacepile";
import { Knot } from "@/components/woven/Knot";
import type {
  MemberFace,
  WantedArea,
} from "@/features/learning/domain/learning";
import { askedKnot } from "@/features/learning/ui/learning-knots";
import { userHue } from "@/lib/user-hue";

const LINK =
  "focus-visible:ring-focus-ring group flex min-h-11 min-w-0 items-center gap-3 rounded-full text-base font-medium outline-none focus-visible:ring-2";

export const facepileOf = (faces: readonly MemberFace[]) =>
  faces.map(({ userId, displayName, avatarUrl }) => ({
    id: userId,
    name: displayName ?? userId,
    hue: userHue(userId),
    src: avatarUrl,
  }));

function openText({ open, openCount }: WantedArea): string {
  const [only] = open;
  return openCount === 1 && only !== undefined
    ? (only.displayName ?? only.userId)
    : `${openCount} take questions`;
}

/** Who answers a question on the area, or the way to a talk where nobody does. */
export function WhoCanBeAsked({
  slug,
  area,
}: Readonly<{ slug: string; area: WantedArea }>) {
  const { tag, canBeAsked, open, openCount } = area;
  const base = `/communities/${slug}`;
  if (openCount > 0) {
    const search = new URLSearchParams({ term: tag, who: "open" });
    return (
      <Link
        to={`${base}/expertise?${search.toString()}`}
        aria-label={`${openText(area)}: ask about ${tag}`}
        className={LINK}
      >
        <span data-knot={askedKnot(tag)} className="shrink-0">
          <MemberFacepile
            members={facepileOf(open)}
            size="size-11 text-sm max-lg:size-9 max-lg:text-xs"
            open
          />
        </span>
        <span className="min-w-0 truncate group-hover:underline">
          {openText(area)}
        </span>
      </Link>
    );
  }
  if (canBeAsked > 0) {
    return (
      <Link
        to={`${base}/expertise?${new URLSearchParams({ term: tag }).toString()}`}
        aria-label={`${canBeAsked} ${canBeAsked === 1 ? "knows" : "know"} ${tag}`}
        className={LINK}
      >
        <Knot
          name={askedKnot(tag)}
          className="size-11 max-lg:size-9 max-lg:text-base"
        >
          {canBeAsked}
        </Knot>
        <span className="group-hover:underline">
          {canBeAsked === 1 ? "knows it" : "know it"}
        </span>
      </Link>
    );
  }
  return (
    <Link
      to={`${base}/backlog?${new URLSearchParams({ ask: tag }).toString()}`}
      aria-label={`Ask for a talk on ${tag}`}
      className="border-strand/60 text-strand-ink hover:bg-strand/15 focus-visible:ring-focus-ring inline-flex min-h-11 w-fit items-center gap-1.5 rounded-full border border-dashed px-5 text-sm font-semibold whitespace-nowrap transition-colors outline-none focus-visible:ring-2"
    >
      <Plus size={16} aria-hidden />
      Ask for a talk
    </Link>
  );
}
