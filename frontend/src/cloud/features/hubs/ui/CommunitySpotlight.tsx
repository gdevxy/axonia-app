import type { CSSProperties } from "react";
import { Link } from "react-router-dom";

import { Billboard } from "@/components/patterns/billboard/Billboard";
import { Avatar } from "@/components/ui/Avatar";
import { Button } from "@/components/ui/Button";
import { CREATE_HERO } from "@/features/community/ui/lobby/lobby-copy";
import { cn } from "@/lib/cn";
import { kindHue } from "@/lib/kind-hue";
import { plural } from "@/lib/plural";

export type SpotlightItem = {
  id: string;
  address: string | null;
  name: string;
  tagline: string | null;
  memberCount: number | null;
  badgeUrl: string | null;
  accentColor: string | null;
};

/** A billboard features at most this many slides: more crowds the dots and loads every image. */
const BILLBOARD_MAX_ITEMS = 5;

const EYEBROW =
  "text-muted-foreground flex items-center gap-3 text-sm font-medium before:h-1 before:w-7 before:rounded-full before:bg-[var(--h)]";
const NAME =
  "font-display text-foreground text-[clamp(2.25rem,4.2vw,3.75rem)] leading-[1.02] font-semibold tracking-[-0.04em] text-balance break-words";
const LEAD = "text-muted-foreground max-w-[46ch] text-lg";

/**
 * One community rendered large, wearing its own accent colour, on the shared billboard.
 * Only the first `BILLBOARD_MAX_ITEMS` are featured, in the caller's order.
 * Two flavours share it: the newcomer's featured gallery (preview-linked names, Join CTA)
 * and a member's "jump back in" (plain names, Open CTA). Shows only card facts.
 */
export function CommunitySpotlight({
  eyebrow,
  items,
  ctaLabel,
  onCta,
  isCtaPending,
  withPreviewLinks,
}: Readonly<{
  eyebrow: string;
  items: ReadonlyArray<SpotlightItem>;
  ctaLabel: string;
  onCta: (id: string) => void;
  isCtaPending: boolean;
  /** Newcomer flavour: the community name links to its public preview. */
  withPreviewLinks: boolean;
}>) {
  return (
    <Billboard
      label={eyebrow}
      items={items.slice(0, BILLBOARD_MAX_ITEMS)}
      itemLabel={(item) => item.name}
      controlsTone="surface"
      controlsClassName="mt-6 justify-start md:static md:mt-6 md:justify-start"
      renderSlide={(item, active) => (
        <SpotlightSlide
          item={item}
          active={active}
          eyebrow={eyebrow}
          ctaLabel={ctaLabel}
          onCta={onCta}
          isCtaPending={isCtaPending}
          withPreviewLinks={withPreviewLinks}
        />
      )}
    />
  );
}

function SpotlightSlide({
  item,
  active,
  eyebrow,
  ctaLabel,
  onCta,
  isCtaPending,
  withPreviewLinks,
}: Readonly<{
  item: SpotlightItem;
  active: boolean;
  eyebrow: string;
  ctaLabel: string;
  onCta: (id: string) => void;
  isCtaPending: boolean;
  withPreviewLinks: boolean;
}>) {
  const hue = item.accentColor ?? kindHue(item.name);
  return (
    <div style={{ "--h": hue } as CSSProperties} className="h-full py-2">
      <div
        className={cn(
          "flex flex-col items-start gap-4 transition-[opacity,translate] duration-500 ease-out",
          active ? "opacity-100" : "opacity-0 motion-safe:translate-x-8",
        )}
      >
        <span className={EYEBROW}>{eyebrow}</span>
        <Avatar
          name={item.name}
          hue={hue}
          src={item.badgeUrl}
          className="mt-2 size-16 text-2xl"
        />
        <h2 className={NAME}>
          {withPreviewLinks && item.address !== null ? (
            <Link to={`/c/${item.address}`} className="hover:underline">
              {item.name}
            </Link>
          ) : (
            item.name
          )}
        </h2>
        {item.tagline !== null && <p className={LEAD}>{item.tagline}</p>}
        <div className="mt-1 flex flex-wrap items-center gap-4">
          <Button
            size="lg"
            onPress={() => onCta(item.id)}
            isDisabled={isCtaPending}
          >
            {ctaLabel}
          </Button>
          {item.memberCount !== null && (
            <span className="text-muted-foreground text-base">
              {plural(item.memberCount, "member")}
            </span>
          )}
        </div>
      </div>
    </div>
  );
}

/**
 * The empty-world flavour: no public communities and no memberships — the
 * spotlight slot itself becomes the invitation to found the first one.
 */
export function CreateHeroSpotlight({
  onCreate,
}: Readonly<{ onCreate: () => void }>) {
  return (
    <section
      aria-label={CREATE_HERO.label}
      style={{ "--h": "var(--primary)" } as CSSProperties}
      className="py-2"
    >
      <div className="flex flex-col items-start gap-4">
        <span className={EYEBROW}>{CREATE_HERO.eyebrow}</span>
        <h2 className={NAME}>{CREATE_HERO.title}</h2>
        <p className={LEAD}>{CREATE_HERO.body}</p>
        <Button size="lg" onPress={onCreate} className="mt-1">
          {CREATE_HERO.action}
        </Button>
      </div>
    </section>
  );
}
