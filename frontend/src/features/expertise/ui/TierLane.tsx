import { ChevronDown } from "lucide-react";
import { useState } from "react";

import { PAGE_FRAME_LIST } from "@/components/patterns/page-frame";
import { isDeclared } from "@/features/expertise/domain/declared-areas";
import type {
  EvidenceItem,
  SelfArea,
  SelfDeclaration,
  Tier,
} from "@/features/expertise/domain/expertise";
import { AreaRow } from "@/features/expertise/ui/AreaRow";
import { OpenToQuestionsMarker } from "@/features/expertise/ui/OpenToQuestionsMarker";
import { TIER_META } from "@/features/expertise/ui/tier-meta";
import { cn } from "@/lib/cn";

interface Props {
  tier: Tier;
  areas: SelfArea[];
  defaultOpen: boolean;
  pageSize?: number;
  onHide: (tag: string) => void;
  onUnhide: (tag: string) => void;
  onDismiss: (item: EvidenceItem, tag: string) => void;
  declarations: SelfDeclaration[];
  onRemoveDeclaration?: ((tag: string) => void) | undefined;
  isRemovingDeclaration?: ((tag: string) => boolean) | undefined;
  slug?: string | undefined;
}

export function TierLane({
  tier,
  areas,
  defaultOpen,
  pageSize = 6,
  onHide,
  onUnhide,
  onDismiss,
  declarations,
  onRemoveDeclaration,
  isRemovingDeclaration,
  slug,
}: Readonly<Props>) {
  const [open, setOpen] = useState(defaultOpen);
  const [shown, setShown] = useState(pageSize);
  const meta = TIER_META[tier];

  if (areas.length === 0) return null;

  return (
    <section className="flex flex-col gap-2">
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen((prev) => !prev)}
        className="group focus-visible:ring-focus-ring flex min-h-11 cursor-pointer items-center gap-2.5 rounded-md text-left outline-none focus-visible:ring-2"
      >
        <span className={cn("size-2.5 rounded-full", meta.dotClassName)} />
        <span className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]">
          {meta.label}
        </span>
        <span className="text-muted-foreground text-lg tabular-nums">
          {areas.length}
        </span>
        <ChevronDown
          size={15}
          aria-hidden
          className={cn(
            "text-muted-foreground ml-auto transition-transform",
            !open && "-rotate-90",
          )}
        />
      </button>

      {open && (
        <div className="flex flex-col">
          <div className={cn(PAGE_FRAME_LIST, "items-start")}>
            {areas.slice(0, shown).map((area) => (
              <AreaRow
                key={area.canonicalTag}
                area={area}
                onHide={onHide}
                onUnhide={onUnhide}
                onDismiss={onDismiss}
                slug={slug}
                marker={
                  isDeclared(area, declarations) ? (
                    <OpenToQuestionsMarker
                      tag={area.canonicalTag}
                      onRemove={onRemoveDeclaration}
                      isRemoving={isRemovingDeclaration?.(area.canonicalTag)}
                    />
                  ) : null
                }
              />
            ))}
          </div>
          {areas.length > shown && (
            <button
              type="button"
              onClick={() => setShown((n) => n + pageSize)}
              className="text-primary-ink min-h-11 cursor-pointer self-start text-sm font-semibold"
            >
              Show {areas.length - shown} more
            </button>
          )}
        </div>
      )}
    </section>
  );
}
