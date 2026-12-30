import type {
  Finding,
  FindingKind,
  HealthSnapshot,
} from "@/features/health/domain/health";
import { findingText } from "@/features/health/domain/health";
import { cn } from "@/lib/cn";

/** Status colour, never the community's: a finding's mark judges, and the data beside it does not. */
const KIND_MARK: Record<FindingKind, { glyph: string; className: string }> = {
  RISK: { glyph: "!", className: "bg-warning/20 text-warning-ink" },
  GAP: { glyph: "·", className: "bg-surface-sunken text-muted-foreground" },
  STRENGTH: { glyph: "✓", className: "bg-success/20 text-success-ink" },
};

export function FindingList({
  findings,
  snapshot,
}: Readonly<{ findings: Finding[]; snapshot: HealthSnapshot }>) {
  if (findings.length === 0) {
    return null;
  }
  return (
    <ul className="mt-7 flex flex-col gap-3">
      {findings.map((finding) => (
        <li key={finding.code} className="flex items-start gap-3">
          <span
            aria-hidden="true"
            className={cn(
              "mt-0.5 grid size-6 shrink-0 place-items-center rounded-full text-sm font-bold",
              KIND_MARK[finding.kind].className,
            )}
          >
            {KIND_MARK[finding.kind].glyph}
          </span>
          <p className="text-foreground text-base leading-snug">
            {findingText(finding.code, snapshot)}
          </p>
        </li>
      ))}
    </ul>
  );
}
