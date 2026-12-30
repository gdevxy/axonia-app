import { ChevronDown } from "lucide-react";
import { useState } from "react";
import { useNavigate } from "react-router-dom";

import {
  communityMorphId,
  MorphPart,
} from "@/components/patterns/morph/MorphPart";
import { Avatar } from "@/components/ui/Avatar";
import { MenuButton, MenuItem } from "@/components/ui/Menu";
import { pendingCeremonySlug } from "@/features/community/api/ceremony-handoff";
import { useCommunities } from "@/features/community/api/use-communities";
import type { Community } from "@/features/community/domain/community";
import { communityHue } from "@/features/community/ui/community-accent";
import { cn } from "@/lib/cn";
import { kindHue } from "@/lib/kind-hue";

const BROWSE_ALL = "__all__";

/**
 * The switcher trigger's resting face, shared by every community-scoped
 * switcher (within-org `CommunitySwitcher` and the hub-flat
 * `CommunityIdentityChip`) so a near-copy trigger never trips jscpd.
 */
export function SwitcherTile({
  name,
  hue,
  src = null,
  opens = false,
  slug,
}: Readonly<{
  name: string;
  hue: string;
  src?: string | null;
  /** Whether it opens a list, which a pointer and a glyph then say. */
  opens?: boolean;
  /** The community the tile stands for, which a card of the lobby turns into on the way in. */
  slug: string;
}>) {
  // The pop marks a switch, not the tile appearing: played on every mount, it left an empty slot
  // beside the avatar on each load and each entry into the community shell. Each change of name
  // plays it once, back to the first community too, and it ends with its animation.
  const [shown, setShown] = useState(name);
  const [switched, setSwitched] = useState(false);
  if (name !== shown) {
    setShown(name);
    setSwitched(true);
  }
  const morphId =
    pendingCeremonySlug() === slug ? undefined : communityMorphId(slug);
  return (
    <span
      className={cn(
        "flex min-h-11 min-w-0 items-center gap-2.5 rounded-full py-1 pr-1 pl-1 text-left transition-colors sm:pr-3",
        opens && "hover:bg-surface-sunken/70",
      )}
    >
      <MorphPart part="badge" id={morphId}>
        <span className="inline-flex shrink-0 max-[25rem]:hidden">
          <Avatar name={name} hue={hue} src={src} />
        </span>
      </MorphPart>
      <MorphPart part="name" id={morphId}>
        <span className="min-w-0 truncate">
          {/* Keyed on the name so each later switch replays the pop. */}
          <span
            key={name}
            title={name}
            onAnimationEnd={() => setSwitched(false)}
            className={cn(
              "font-display text-foreground block truncate text-base font-semibold tracking-tight sm:max-w-56 lg:max-w-32 xl:max-w-52 2xl:max-w-80",
              switched && "motion-safe:animate-[count-pop_0.3s_ease]",
            )}
          >
            {name}
          </span>
        </span>
      </MorphPart>
      {opens && (
        <ChevronDown
          size={16}
          aria-hidden
          className="text-muted-foreground shrink-0"
        />
      )}
    </span>
  );
}

export function CommunitySwitcher({
  current,
}: Readonly<{ current: Community }>) {
  const navigate = useNavigate();
  const { data } = useCommunities({ page: 0, size: 20 });
  const communities = data?.content ?? [current];

  return (
    <MenuButton
      label={`${current.name}, switch community`}
      onAction={(key) => {
        void navigate(
          key === BROWSE_ALL ? "/communities" : `/communities/${key}`,
        );
      }}
      trigger={
        <SwitcherTile
          slug={current.slug}
          name={current.name}
          hue={communityHue(current)}
          src={current.badgeUrl ?? null}
          opens
        />
      }
    >
      {communities.map((community) => (
        <MenuItem key={community.slug} id={community.slug}>
          <Avatar
            name={community.name}
            hue={community.accentColor ?? kindHue(String(community.kindId))}
            src={community.badgeUrl ?? null}
            className="size-7 text-xs"
          />
          <span className="flex-1 truncate">{community.name}</span>
          {community.slug === current.slug && (
            <span aria-hidden className="text-primary-ink">
              ✓
            </span>
          )}
        </MenuItem>
      ))}
      <MenuItem id={BROWSE_ALL}>Browse all communities</MenuItem>
    </MenuButton>
  );
}
