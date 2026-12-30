import { Link } from "react-router-dom";

import { AnimatedCount } from "@/components/ui/AnimatedCount";
import { HeartIcon } from "@/components/ui/HeartIcon";
import { SectionTypeIcon } from "@/features/events/ui/section-type-visual";
import { TypeIcon } from "@/features/knowledge/ui/type-visual";
import type { RecognizedContribution } from "@/features/recognition/domain/recognition";
import { CONTRIBUTION_META } from "@/features/recognition/ui/contribution-meta";
import type { CardReplay } from "@/features/recognition/ui/use-impact-replay";
import { cn } from "@/lib/cn";
import { relativeTime } from "@/lib/period";
import { useNow } from "@/lib/use-wake-at";

// The love count carries the reaction visually (heart + number, as everywhere
// else); the sentence lives on as the accessible label for screen readers.
function peopleLabel(n: number): string {
  return `Appreciated by ${n} ${n === 1 ? "person" : "people"}`;
}

// The real type badge — section type for talks, artifact type for artifacts —
// falling back to the generic per-kind chip when the source type no longer resolves.
function TypeBadge({
  contribution,
}: Readonly<{ contribution: RecognizedContribution }>) {
  const { contributionType, typeId, typeLabel, typeIcon, typeAccentColor } =
    contribution;

  if (typeId !== null && typeLabel !== null) {
    const Badge =
      contributionType === "SLOT_PRESENTED" ? SectionTypeIcon : TypeIcon;
    return (
      <Badge
        typeId={typeId}
        label={typeLabel}
        icon={typeIcon}
        accentColor={typeAccentColor}
        size={16}
      />
    );
  }

  const meta = CONTRIBUTION_META[contributionType];
  const Icon = meta.icon;
  return (
    <span
      aria-hidden
      className={`flex size-8 items-center justify-center rounded-lg text-[color-mix(in_srgb,var(--foreground)_80%,transparent)] ${meta.chipClassName}`}
    >
      <Icon size={15} />
    </span>
  );
}

// Where the title links: an artifact filters the library to itself; a talk opens
// the session it happened in (or the schedule if that session is no longer known).
function sourceHref(
  contribution: RecognizedContribution,
  slug: string,
): string {
  if (contribution.contributionType === "ARTIFACT_CAPTURED") {
    return `/communities/${slug}/library?q=${encodeURIComponent(contribution.title)}`;
  }
  if (contribution.sessionId !== null) {
    return `/communities/${slug}/sessions/${contribution.sessionId}`;
  }
  return `/communities/${slug}/schedule`;
}

const CARD_CLASS =
  "relative flex items-start gap-4 border-t py-4 transition-[border-color,background-color] duration-500";
const FRESH_CLASS =
  "border-primary/50 bg-[linear-gradient(90deg,color-mix(in_srgb,var(--primary)_9%,transparent),transparent)]";

function loveLineLabel(count: number, replay: CardReplay | undefined): string {
  if (replay?.marked !== true) return peopleLabel(count);
  return `${peopleLabel(count)}, ${replay.newLoves} new`;
}

function shownCount(count: number, replay: CardReplay | undefined): number {
  return Math.max(0, count - (replay?.pending ?? 0));
}

// AnimatedCount pops on mount, so a count only animates once the replay has ticked it.
function LoveCount({
  count,
  replay,
}: Readonly<{ count: number; replay: CardReplay | undefined }>) {
  const value = shownCount(count, replay);
  if (replay !== undefined && replay.pending !== replay.newLoves)
    return <AnimatedCount value={value} />;
  return <span className="inline-block tabular-nums">{value}</span>;
}

// The visible line is hidden from assistive tech; one sr-only sentence carries it, since a
// paragraph cannot be named by aria-label.
function LoveLine({
  count,
  replay,
  heartRef,
}: Readonly<{
  count: number;
  replay: CardReplay | undefined;
  heartRef: ((element: HTMLElement | null) => void) | undefined;
}>) {
  return (
    <p className="text-primary-ink inline-flex items-center gap-1.5 text-sm tabular-nums">
      <span ref={heartRef} aria-hidden className="inline-flex">
        <HeartIcon filled />
      </span>
      <span aria-hidden data-love-count className="inline-flex">
        <LoveCount count={count} replay={replay} />
      </span>
      {replay?.marked === true && (
        <span
          aria-hidden
          className="text-primary-ink bg-primary/10 rounded-full px-1.5 text-xs font-semibold"
        >
          +{replay.newLoves}
        </span>
      )}
      <span className="sr-only">{loveLineLabel(count, replay)}</span>
    </p>
  );
}

export function ContributionCard({
  contribution,
  replay,
  heartRef,
}: Readonly<{
  contribution: RecognizedContribution;
  replay?: CardReplay | undefined;
  heartRef?: ((element: HTMLElement | null) => void) | undefined;
}>) {
  const meta = CONTRIBUTION_META[contribution.contributionType];
  const date = relativeTime(contribution.occurredAt, useNow());
  const slug = contribution.communitySlug;
  const linkable = slug !== null && slug !== "";
  const kindLabel = contribution.typeLabel ?? meta.noun;

  return (
    <li
      className={cn(
        CARD_CLASS,
        replay?.marked === true ? FRESH_CLASS : "border-border",
      )}
    >
      <span aria-hidden className="mt-0.5 shrink-0">
        <TypeBadge contribution={contribution} />
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex items-start justify-between gap-3">
          {linkable ? (
            <Link
              to={sourceHref(contribution, slug)}
              className="text-foreground hover:text-primary-ink min-w-0 font-semibold wrap-anywhere underline-offset-4 hover:underline"
            >
              {contribution.title}
            </Link>
          ) : (
            <span className="text-foreground min-w-0 font-semibold wrap-anywhere">
              {contribution.title}
            </span>
          )}
          <span className="text-muted-foreground shrink-0 text-sm">{date}</span>
        </div>
        <div className="mt-0.5 flex flex-wrap items-center gap-x-4 gap-y-1">
          <p className="text-muted-foreground text-sm first-letter:uppercase">
            {kindLabel}
          </p>
          {contribution.loveCount > 0 && (
            <LoveLine
              count={contribution.loveCount}
              replay={replay}
              heartRef={heartRef}
            />
          )}
        </div>
      </div>
    </li>
  );
}
