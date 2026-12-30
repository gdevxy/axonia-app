import type { CSSProperties } from "react";

import type { NowMarker } from "@/features/events/domain/now-marker";

/**
 * Where a running session has got to: the hour it is now, lit on the thread itself, which is
 * faded behind it and full ahead of it.
 *
 * It is placed against its row rather than the whole programme, because a row is as tall as its
 * minutes or as tall as its contents, whichever is more. The clamp keeps it off the row's node.
 */
export function NowMark({ marker }: Readonly<{ marker: NowMarker }>) {
  return (
    <span
      data-testid="now-marker"
      className="timeline-beacon bg-primary text-primary-foreground outline-background absolute top-[clamp(4.25rem,var(--at),calc(100%_-_1rem))] left-1/2 -translate-x-1/2 -translate-y-1/2 rounded-full px-1.5 py-0.5 text-xs font-bold tabular-nums outline-3"
      style={
        { "--at": `${(marker.fraction * 100).toFixed(1)}%` } as CSSProperties
      }
    >
      <span className="sr-only">Now, </span>
      {marker.label}
    </span>
  );
}
