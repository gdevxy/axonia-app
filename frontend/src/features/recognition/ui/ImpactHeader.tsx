import { useEffect, useState } from "react";

import { MixBar } from "@/components/patterns/MixBar";
import { OwnPageHeader } from "@/components/patterns/OwnPageHeader";
import { HeartIcon } from "@/components/ui/HeartIcon";
import { useMe } from "@/features/identity/api/use-me";
import { ownIdentity } from "@/features/identity/domain/own-identity";
import type { RecognizedContribution } from "@/features/recognition/domain/recognition";
import {
  CONTRIBUTION_META,
  CONTRIBUTION_ORDER,
} from "@/features/recognition/ui/contribution-meta";
import { summarizeImpact } from "@/features/recognition/ui/impact-summary";
import { cn } from "@/lib/cn";

const SUMMARY_SLOT =
  "grid motion-safe:transition-[grid-template-rows,opacity] motion-safe:duration-320 motion-safe:ease-out";
const SUMMARY_COLLAPSED = "grid-rows-[minmax(0,0fr)] opacity-0";
const SUMMARY_EXPANDED = "grid-rows-[minmax(0,1fr)] opacity-100";

// Mounts collapsed and opens two frames later, so the collapsed state paints before the glide.
function useOpenAfterPaint(): boolean {
  const [open, setOpen] = useState(false);
  useEffect(() => {
    let second = 0;
    const first = requestAnimationFrame(() => {
      second = requestAnimationFrame(() => setOpen(true));
    });
    return () => {
      cancelAnimationFrame(first);
      cancelAnimationFrame(second);
    };
  }, []);
  return open;
}

function ReplaySummaryLine({ text }: Readonly<{ text: string }>) {
  const open = useOpenAfterPaint();
  return (
    <div
      data-state={open ? "expanded" : "collapsed"}
      className={cn(SUMMARY_SLOT, open ? SUMMARY_EXPANDED : SUMMARY_COLLAPSED)}
    >
      <div className="min-h-0 overflow-hidden">
        <p className="text-primary-ink inline-flex items-center gap-2 text-base font-medium">
          <HeartIcon filled />
          {text}
        </p>
      </div>
    </div>
  );
}

function ReplaySummary({ text }: Readonly<{ text: string | null }>) {
  return text === null ? null : <ReplaySummaryLine text={text} />;
}

/** `items` is undefined when the contributions could not load: the header then names the member
 *  and claims nothing about what they contributed. */
export function ImpactHeader({
  items,
  scoped = false,
  avatarRef,
  replaySummary = null,
}: Readonly<{
  items: RecognizedContribution[] | undefined;
  scoped?: boolean;
  avatarRef?: ((element: HTMLElement | null) => void) | undefined;
  replaySummary?: string | null;
}>) {
  const me = useMe();
  const summary =
    items === undefined ? undefined : summarizeImpact(items, { scoped });
  return (
    <OwnPageHeader
      title="My impact"
      person={ownIdentity(me.data)}
      subject={me.data?.id ?? null}
      standing={summary?.standing}
      avatarRef={avatarRef}
    >
      <ReplaySummary text={replaySummary} />
      {summary !== undefined && (
        <MixBar
          parts={CONTRIBUTION_ORDER.map((type) => {
            const { noun, nounPlural, dotClassName } = CONTRIBUTION_META[type];
            const count = summary.counts[type];
            return {
              key: type,
              label: `${count} ${count === 1 ? noun : nounPlural}`,
              count,
              dotClassName,
            };
          })}
        />
      )}
    </OwnPageHeader>
  );
}
