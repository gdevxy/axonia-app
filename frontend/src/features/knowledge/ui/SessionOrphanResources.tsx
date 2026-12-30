import type { ReactNode } from "react";

import { useSessionResources } from "@/features/knowledge/api/use-session-resources";
import { ResourceList } from "@/features/knowledge/ui/ResourceList";

interface Props {
  slug: string;
  sessionId: number;
  knownSegmentIds: number[];
  canManage?: boolean;
  /** What adds one more, beside the heading. */
  action?: ReactNode;
}

export function SessionOrphanResources({
  slug,
  sessionId,
  knownSegmentIds,
  canManage = false,
  action = null,
}: Readonly<Props>) {
  const query = useSessionResources(slug, sessionId);
  const known = new Set(knownSegmentIds);
  const orphans = (query.data ?? []).filter(
    (r) => r.segmentId === null || !known.has(r.segmentId),
  );

  if (orphans.length === 0 && action === null) {
    return null;
  }
  return (
    <section
      aria-label="Resources"
      className="border-border flex flex-col gap-3 border-t pt-5"
    >
      <div className="flex min-h-9 flex-wrap items-center justify-between gap-x-3 gap-y-1">
        <h2 className="font-display text-foreground text-xl font-semibold tracking-[-0.02em]">
          Resources
        </h2>
        {action}
      </div>
      <ResourceList
        slug={slug}
        sessionId={sessionId}
        resources={orphans}
        canManage={canManage}
      />
    </section>
  );
}
