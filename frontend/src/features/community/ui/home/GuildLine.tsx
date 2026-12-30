import { useState } from "react";

import {
  communityMorphId,
  MorphPart,
} from "@/components/patterns/morph/MorphPart";
import { pendingCeremonySlug } from "@/features/community/api/ceremony-handoff";
import type { Community } from "@/features/community/domain/community";
import { focalPosition } from "@/features/community/ui/community-accent";
import { plural } from "@/lib/plural";

/** Whose sessions these are: the mark a guild chose, its name and how many it counts. */
export function GuildLine({ community }: Readonly<{ community: Community }>) {
  const morphId =
    pendingCeremonySlug() === community.slug
      ? undefined
      : communityMorphId(community.slug);
  const [missing, setMissing] = useState<string | null>(null);
  const badge = community.badgeUrl ?? null;
  return (
    <div className="mb-5 flex items-center gap-3">
      {badge !== null && badge !== missing && (
        <MorphPart part="badge" id={morphId}>
          <img
            src={badge}
            alt=""
            onError={() => setMissing(badge)}
            style={{ objectPosition: focalPosition(community.badgeFocus) }}
            className="size-9 shrink-0 rounded-xl object-cover"
          />
        </MorphPart>
      )}
      <p className="text-muted-foreground flex min-w-0 flex-wrap gap-x-2 text-base leading-tight">
        <MorphPart part="name" id={morphId}>
          <span className="text-foreground inline-block max-w-full font-semibold break-words">
            {community.name}
          </span>
        </MorphPart>
        <span className="whitespace-nowrap">
          {plural(community.memberCount, "member")}
        </span>
      </p>
    </div>
  );
}
