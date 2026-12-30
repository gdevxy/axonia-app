import type { CSSProperties, ReactNode } from "react";

import { ClampedText } from "@/components/patterns/ClampedText";
import { KindBadge } from "@/components/patterns/KindBadge";
import { MorphPart } from "@/components/patterns/morph/MorphPart";
import { AnimatedCount } from "@/components/ui/AnimatedCount";
import {
  type Community,
  isArchived,
} from "@/features/community/domain/community";
import {
  communityHue,
  focalPosition,
  IDENTITY_WASH,
} from "@/features/community/ui/community-accent";
import type { HeroLayout } from "@/features/community/ui/hero-layout";
import { cn } from "@/lib/cn";
import { pluralWord } from "@/lib/plural";

interface HeroIdentityProps {
  community: Community;
  hasBanner: boolean;
  showBadge: boolean;
  editing: boolean;
  badgeOverlay?: ReactNode;
  meta?: ReactNode;
  footer?: ReactNode;
  morphId?: string | undefined;
  layout: HeroLayout;
  folded: boolean;
}

interface Look {
  readonly ground: (hasBanner: boolean) => string;
  readonly content: string;
  readonly badge: (hasBanner: boolean) => string;
  readonly badgeImage: string;
  readonly name: string;
  readonly footer: string;
}

const CARD: Look = {
  ground: (hasBanner) => (hasBanner ? "px-8 pb-8" : "p-8"),
  content: "",
  badge: (hasBanner) => (hasBanner ? "mb-3 -mt-14" : "mb-3 mt-0"),
  badgeImage: "size-24",
  name: "mt-3 text-4xl",
  footer: "mt-5",
};

const BAND: Look = {
  ground: (hasBanner) =>
    cn(
      "min-w-0 px-5 pb-5 md:py-7 lg:px-8",
      hasBanner ? "md:w-[54%]" : "pt-5 md:w-full",
    ),
  content: "md:flex md:items-start md:gap-6",
  badge: (hasBanner) => cn("shrink-0 max-md:mb-2", hasBanner && "max-md:-mt-9"),
  badgeImage: "size-16 lg:size-24",
  name: "mt-2 text-2xl break-words",
  footer: "mt-4",
};

function groundStyle(
  layout: HeroLayout,
  hasBanner: boolean,
): CSSProperties | undefined {
  if (layout === "band") return undefined;
  return hasBanner ? IDENTITY_WASH : { backgroundColor: "var(--surface)" };
}

function Badge({
  community,
  look,
  hasBanner,
  editing,
  overlay,
  morphId,
}: Readonly<{
  community: Community;
  look: Look;
  hasBanner: boolean;
  editing: boolean;
  overlay?: ReactNode;
  morphId: string | undefined;
}>) {
  return (
    <div
      data-focal-frame
      data-ceremony-part="badge"
      className={cn(
        "relative inline-flex",
        look.badge(hasBanner),
        editing && "group/badge",
        editing && community.badgeUrl == null && "size-24",
      )}
    >
      {community.badgeUrl != null && (
        <MorphPart part="badge" id={morphId}>
          <img
            data-focal-image
            src={community.badgeUrl}
            alt={community.name}
            style={{ objectPosition: focalPosition(community.badgeFocus) }}
            className={cn(
              "border-surface rounded-2xl border-4 object-cover shadow-md outline-3 -outline-offset-7 outline-[var(--community-accent)]",
              look.badgeImage,
            )}
          />
        </MorphPart>
      )}
      {overlay}
    </div>
  );
}

function Description({
  text,
  layout,
  folded,
}: Readonly<{ text: string; layout: HeroLayout; folded: boolean }>) {
  if (text.trim() === "") return null;
  if (layout === "card") {
    return (
      <p
        data-ceremony-part="description"
        className="text-foreground mt-2.5 max-w-prose text-lg"
      >
        {text}
      </p>
    );
  }
  return (
    <div data-ceremony-part="description" className="mt-2 max-w-prose">
      <ClampedText
        key={text}
        text={text}
        folded={folded}
        className="text-foreground line-clamp-3 text-base break-words lg:text-lg"
      />
    </div>
  );
}

export function HeroIdentity({
  community,
  hasBanner,
  showBadge,
  editing,
  badgeOverlay,
  meta,
  footer,
  morphId,
  layout,
  folded,
}: Readonly<HeroIdentityProps>) {
  const look = layout === "band" ? BAND : CARD;
  return (
    <div
      data-ceremony-part="identity"
      className={cn("relative", look.ground(hasBanner))}
      style={groundStyle(layout, hasBanner)}
    >
      {/* The ground stays under the hero's ambient field; only the content rises over it. */}
      <div className={cn("relative z-[2]", look.content)}>
        {showBadge && (
          <Badge
            community={community}
            look={look}
            hasBanner={hasBanner}
            editing={editing}
            overlay={badgeOverlay}
            morphId={morphId}
          />
        )}
        <div className="min-w-0">
          <div
            data-ceremony-part="meta"
            className={cn(
              "text-muted-foreground flex flex-wrap items-center gap-2 text-sm",
              layout === "band" && !hasBanner && !showBadge && "pr-12",
            )}
          >
            <KindBadge
              kindId={community.kindId}
              label={community.kind}
              accentColor={communityHue(community)}
            />
            {meta}
            <span>
              <AnimatedCount value={community.memberCount} />{" "}
              {pluralWord(community.memberCount, "member")}
            </span>
          </div>
          <h2
            data-ceremony-part="name"
            className={cn(
              "font-display text-foreground font-bold tracking-tight",
              look.name,
            )}
          >
            <MorphPart part="name" id={morphId}>
              <span className="inline-block max-w-full">{community.name}</span>
            </MorphPart>
          </h2>
          <Description
            text={community.description ?? ""}
            layout={layout}
            folded={folded}
          />
          {isArchived(community) && (
            <p className="text-muted-foreground mt-2 text-sm font-medium">
              Archived
            </p>
          )}
          {footer && (
            <div data-ceremony-part="footer" className={look.footer}>
              {footer}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
