import { useState } from "react";

import { ThreadCover } from "@/components/patterns/thread-cover/ThreadCover";
import type { LobbyItem } from "@/features/community/domain/lobby";
import { focalPosition } from "@/features/community/ui/community-accent";
import { SESSION_THIS_WEEK } from "@/features/community/ui/lobby/lobby-copy";
import { cn } from "@/lib/cn";

/** The pulsing mark of a session in the next seven days. */
export function LiveDot({ className }: Readonly<{ className?: string }>) {
  return (
    <span
      role="img"
      aria-label={SESSION_THIS_WEEK}
      className={cn(
        "bg-success size-2 flex-none rounded-full motion-safe:animate-[signal-pulse_2.2s_ease-out_infinite]",
        className,
      )}
    />
  );
}

/** The community's hero at its focal point, or its own threads when it has none that loads. */
export function LobbyArt({
  item,
  className,
}: Readonly<{ item: LobbyItem; className?: string }>) {
  const [broken, setBroken] = useState<LobbyItem["heroUrl"]>(null);
  if (item.heroUrl == null || item.heroUrl === broken) {
    return <ThreadCover name={item.slug} className={className} />;
  }
  return (
    <img
      src={item.heroUrl}
      alt=""
      onError={() => setBroken(item.heroUrl)}
      className={cn("absolute inset-0 size-full object-cover", className)}
      style={{ objectPosition: focalPosition(item.heroFocus) }}
    />
  );
}
