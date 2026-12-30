import type { TopicKind } from "@/features/events/domain/topic";
import { cn } from "@/lib/cn";

const KIND_BADGE: Record<TopicKind, { label: string; dot: string }> = {
  REQUEST: { label: "Request", dot: "border-muted-foreground border-2" },
  OFFER: { label: "Offer", dot: "bg-success" },
};

/** An offer has somebody behind it, so its mark is filled; a request still waits for one. */
export function TopicKindBadge({ kind }: Readonly<{ kind: TopicKind }>) {
  const { label, dot } = KIND_BADGE[kind];
  return (
    <span className="text-muted-foreground inline-flex items-center gap-2 text-sm font-medium">
      <span aria-hidden className={cn("size-2.5 rounded-full", dot)} />
      {label}
    </span>
  );
}
