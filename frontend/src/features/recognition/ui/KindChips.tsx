import { Button } from "@/components/ui/Button";
import type { ContributionKind } from "@/features/recognition/domain/contribution-filter";
import { cn } from "@/lib/cn";

const KINDS: ReadonlyArray<{ id: ContributionKind; label: string }> = [
  { id: "ALL", label: "All" },
  { id: "SLOT_PRESENTED", label: "Talks" },
  { id: "ARTIFACT_CAPTURED", label: "Artifacts" },
];

const chipBase =
  "min-h-10 items-center gap-1.5 rounded-full border px-4 text-sm font-medium transition-colors";

interface Props {
  selected: ContributionKind;
  onSelect: (kind: ContributionKind) => void;
}

/**
 * A chip row over the contribution-kind vocabulary (All/Talks/Artifacts),
 * matching the look of the Saved page's TypeChips row.
 */
export function KindChips({ selected, onSelect }: Readonly<Props>) {
  return (
    <div className="flex flex-wrap items-center gap-2">
      {KINDS.map((kind) => {
        const active = kind.id === selected;
        return (
          <Button
            key={kind.id}
            variant="ghost"
            size="sm"
            aria-pressed={active}
            onPress={() => onSelect(kind.id)}
            className={cn(
              chipBase,
              active
                ? "border-foreground bg-foreground text-background hover:bg-foreground"
                : "border-border-strong text-foreground hover:border-foreground bg-transparent hover:bg-transparent",
            )}
          >
            {kind.label}
          </Button>
        );
      })}
    </div>
  );
}
