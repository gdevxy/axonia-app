import { useRef, useState } from "react";
import { Focusable, TooltipTrigger } from "react-aria-components";

import { currentUserId } from "@/auth/current-user";
import { AnimatedCount } from "@/components/ui/AnimatedCount";
import { Button } from "@/components/ui/Button";
import { HeartIcon } from "@/components/ui/HeartIcon";
import { Tooltip } from "@/components/ui/Tooltip";
import {
  useLove,
  useLoveSummary,
  useUnlove,
} from "@/features/recognition/api/use-recognition";
import type { ContributionKey } from "@/features/recognition/domain/recognition";
import { recognitionErrorMessage } from "@/features/recognition/recognition-errors";
import { AnimatedLoveButton } from "@/features/recognition/ui/AnimatedLoveButton";
import { launchLoveFlight } from "@/features/recognition/ui/love-flight";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";

/** `inline` = heart + count in a row (default); `stacked` = compact vertical
 * control for a fixed-width rail, with an icon-only first-love prompt. */
export type LoveLayout = "inline" | "stacked";

// A fixed circle, so it lines up with the save button beside it at rest and once loved.
const STACKED_BTN = "size-11 flex-col gap-0 p-0 text-xs";

function layoutClasses(layout: LoveLayout) {
  const stacked = layout === "stacked";
  return {
    stacked,
    orient: stacked ? "flex-col gap-0.5" : "gap-1.5",
    btn: stacked ? STACKED_BTN : "gap-1.5",
    wrap: stacked ? "items-center" : "items-start",
  };
}

const lovesLabel = (n: number) => (n === 1 ? "love" : "loves");

const OWN_WORK = "Own work cannot be loved";

function isOwnContribution(contributorUserIds: string[] | undefined): boolean {
  const viewer = currentUserId();
  return viewer !== undefined && !!contributorUserIds?.includes(viewer);
}

/** The heart on the viewer's own work: in its place and greyed out, with what others gave. */
function OwnContribution({
  count,
  orient,
  stacked,
}: Readonly<{ count: number; orient: string; stacked: boolean }>) {
  const [isOpen, setOpen] = useState(false);
  return (
    <TooltipTrigger delay={300} isOpen={isOpen} onOpenChange={setOpen}>
      <Focusable>
        <button
          type="button"
          aria-disabled="true"
          aria-label={
            count === 0
              ? OWN_WORK
              : `${count} ${lovesLabel(count)}. ${OWN_WORK}`
          }
          onClick={() => setOpen(true)}
          className={cn(
            "text-muted-foreground focus-visible:ring-focus-ring flex cursor-not-allowed items-center rounded-full tabular-nums outline-none focus-visible:ring-2",
            stacked
              ? "size-11 justify-center text-xs"
              : "min-h-11 px-3 text-sm sm:min-h-9",
            orient,
          )}
        >
          <HeartIcon filled={count > 0} className="opacity-50" />
          {count > 0 && <AnimatedCount value={count} />}
        </button>
      </Focusable>
      <Tooltip placement="top">{OWN_WORK}</Tooltip>
    </TooltipTrigger>
  );
}

const POP =
  "motion-safe:animate-[heart-pop_280ms_var(--ease-standard,ease-out)]";

type Burster = { key: number; bx: string; by: string; delay: number };

const BURST_ANGLES = [0, 45, 90, 135, 180, 225, 270, 315];

// ── Main export ───────────────────────────────────────────────────────────────

export function LoveAction({
  contribution,
  contributorUserIds,
  layout = "inline",
}: Readonly<{
  contribution: ContributionKey;
  /** Current contributors; the heart is greyed out for each of them. */
  contributorUserIds?: string[];
  layout?: LoveLayout;
}>) {
  const summary = useLoveSummary(contribution);
  const love = useLove(contribution);
  const unlove = useUnlove(contribution);

  const count = summary.data?.count ?? 0;
  const loved = summary.data?.viewerHasLoved ?? false;

  const { stacked, orient, btn, wrap } = layoutClasses(layout);

  const [bursters, setBursters] = useState<Burster[]>([]);

  function spawnBurst() {
    setBursters(
      BURST_ANGLES.map((deg, i) => {
        const rad = (deg * Math.PI) / 180;
        const dist = 48 + Math.random() * 20;
        return {
          key: i,
          bx: `${Math.cos(rad) * dist}px`,
          by: `${Math.sin(rad) * dist}px`,
          delay: Math.floor(Math.random() * 80),
        };
      }),
    );
  }

  const heartRef = useRef<HTMLSpanElement>(null);
  const reducedMotion = useMediaQuery("(prefers-reduced-motion: reduce)");

  function celebrate() {
    if (reducedMotion || !heartRef.current) return;
    const launched = launchLoveFlight({
      contribution,
      viewerId: currentUserId() ?? null,
      origin: heartRef.current,
    });
    if (!launched) spawnBurst();
  }

  function removeBurster(key: number) {
    setBursters((prev) => prev.filter((b) => b.key !== key));
  }

  if (isOwnContribution(contributorUserIds) && !loved) {
    return <OwnContribution count={count} orient={orient} stacked={stacked} />;
  }

  function control() {
    if (loved) {
      return (
        <Button
          variant="ghost"
          size="sm"
          aria-label={`Unlove, ${count} ${lovesLabel(count)}`}
          className={cn("text-primary-ink", btn)}
          isDisabled={unlove.isPending}
          onPress={() => unlove.mutate()}
        >
          <HeartIcon key="loved" filled className={POP} />
          <AnimatedCount value={count} />
        </Button>
      );
    }
    if (count === 0) {
      return (
        <AnimatedLoveButton
          btn={btn}
          {...(stacked ? { ariaLabel: "Love it!" } : {})}
          isPending={love.isPending}
          onPress={() => {
            celebrate();
            love.mutate();
          }}
        >
          <span ref={heartRef} className="inline-flex">
            <HeartIcon />
          </span>
          {stacked ? null : "Love it!"}
        </AnimatedLoveButton>
      );
    }
    return (
      <AnimatedLoveButton
        btn={btn}
        ariaLabel={`Love, ${count} ${lovesLabel(count)}`}
        isPending={love.isPending}
        onPress={() => {
          celebrate();
          love.mutate();
        }}
      >
        <span ref={heartRef} className="inline-flex">
          <HeartIcon key="unloved" className={POP} />
        </span>
        <AnimatedCount value={count} />
      </AnimatedLoveButton>
    );
  }

  return (
    <div className={cn("flex flex-col gap-2", wrap)}>
      <div className="relative">
        {control()}
        {bursters.map((b) => (
          <span
            key={b.key}
            aria-hidden
            className="text-primary pointer-events-none absolute"
            style={
              {
                left: "50%",
                top: "50%",
                marginLeft: "-6px",
                marginTop: "-6px",
                fontSize: "13px",
                "--bx": b.bx,
                "--by": b.by,
                animation: `burst-fly 600ms ease-out ${b.delay}ms forwards`,
              } as React.CSSProperties
            }
            onAnimationEnd={() => removeBurster(b.key)}
          >
            ♥
          </span>
        ))}
      </div>
      {love.isError && (
        <p role="alert" className="text-danger-ink text-sm">
          {recognitionErrorMessage(love.error)}
        </p>
      )}
    </div>
  );
}
