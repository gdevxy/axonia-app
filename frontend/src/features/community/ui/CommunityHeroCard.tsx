import { type ReactNode, type SyntheticEvent, useState } from "react";

import type { Community } from "@/features/community/domain/community";
import { BandPicture } from "@/features/community/ui/BandPicture";
import {
  accentVariables,
  BAND_GROUND,
} from "@/features/community/ui/community-accent";
import type { HeroLayout } from "@/features/community/ui/hero-layout";
import { HeroBanner } from "@/features/community/ui/HeroBanner";
import { HeroIdentity } from "@/features/community/ui/HeroIdentity";
import { cn } from "@/lib/cn";

interface Props {
  community: Community;
  editing?: boolean;
  footer?: ReactNode;
  meta?: ReactNode;
  bannerOverlay?: ReactNode;
  badgeOverlay?: ReactNode;
  cornerControl?: ReactNode;
  backdrop?: ReactNode;
  morphId?: string | undefined;
  layout?: HeroLayout | undefined;
  /** Holds a long description cut, for a card that a staged copy of it is about to land on. */
  folded?: boolean;
}

/** The community without the pictures that cannot be loaded, and what listens for those. */
function useLoadedPictures(community: Community) {
  const [broken, setBroken] = useState<ReadonlySet<string>>(new Set());
  const loaded = (url: string | null | undefined) =>
    url == null || broken.has(url) ? null : url;
  return {
    shown: {
      ...community,
      heroUrl: loaded(community.heroUrl),
      badgeUrl: loaded(community.badgeUrl),
    },
    onErrorCapture: ({ target }: SyntheticEvent) => {
      if (!(target instanceof HTMLImageElement)) return;
      const url = target.getAttribute("src");
      if (url !== null) setBroken((known) => new Set(known).add(url));
    },
  };
}

/** The guild's picture as the layout holds it; the editor keeps a place for one not chosen yet. */
function Picture({
  community,
  layout,
  editing,
  overlay,
  morphId,
}: Readonly<{
  community: Community;
  layout: HeroLayout;
  editing: boolean;
  overlay: ReactNode;
  morphId: string | undefined;
}>) {
  const heroUrl = community.heroUrl ?? null;
  if (heroUrl === null && !editing) return null;
  if (layout === "band" && heroUrl !== null) {
    return <BandPicture heroUrl={heroUrl} focus={community.heroFocus} />;
  }
  return (
    <HeroBanner
      heroUrl={heroUrl}
      focus={community.heroFocus}
      editing={editing}
      overlay={overlay}
      morphId={morphId}
    />
  );
}

export function CommunityHeroCard({
  community: stored,
  editing = false,
  footer,
  meta,
  bannerOverlay,
  badgeOverlay,
  cornerControl,
  backdrop,
  morphId,
  layout = "card",
  folded = false,
}: Readonly<Props>) {
  const { shown, onErrorCapture } = useLoadedPictures(stored);
  const community = editing ? stored : shown;
  const showBanner = community.heroUrl != null || editing;
  const band = layout === "band";
  const showBadge = community.badgeUrl != null || editing;

  return (
    <section
      aria-label="Community identity"
      className="flex flex-col gap-2"
      style={accentVariables(community)}
      onErrorCapture={onErrorCapture}
    >
      <div
        data-ceremony-part="surface"
        className={cn(
          "border-border bg-surface relative isolate overflow-hidden rounded-lg border shadow-sm",
          band && "md:flex md:min-h-64 md:items-center",
        )}
        style={band ? BAND_GROUND : undefined}
      >
        {backdrop}
        <Picture
          community={community}
          layout={layout}
          editing={editing}
          overlay={bannerOverlay}
          morphId={morphId}
        />
        <HeroIdentity
          community={community}
          hasBanner={showBanner}
          showBadge={showBadge}
          editing={editing}
          badgeOverlay={badgeOverlay}
          meta={meta}
          footer={footer}
          morphId={morphId}
          layout={layout}
          folded={folded}
        />
        {cornerControl && (
          <div className="pointer-events-none absolute inset-0 z-[2] *:pointer-events-auto">
            {cornerControl}
          </div>
        )}
      </div>
    </section>
  );
}
