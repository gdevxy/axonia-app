import { Star } from "lucide-react";
import type { ReactNode } from "react";

import { decoratedAvatarClass } from "@/components/patterns/MemberAvatar";

import type { Ring } from "../domain/ring";
import { maskedRingStyle, RING_STOPS } from "./ring-tokens";

const RING_WIDTH = "2px";

/**
 * The ring's corner mark. Sized as a share of the avatar, because one component draws a size-4 chip
 * and a size-22 hero alike, and capped so it stays a mark on the hero. Its border is a length
 * resolved against the avatar for the same reason: a fixed 2px eats half the disc on a 20px face.
 */
function CornerMark({
  stopA,
  stopB,
}: Readonly<{ stopA: string; stopB: string }>) {
  return (
    <span
      data-testid="ring-mark"
      className="border-surface absolute -right-[3%] -bottom-[3%] grid size-[min(38%,22px)] place-items-center rounded-full border-[clamp(1px,8cqw,2px)]"
      style={{ background: `linear-gradient(140deg, ${stopB}, ${stopA})` }}
    >
      <Star
        className="size-[54%] text-[var(--ring-ink)]"
        fill="currentColor"
        strokeWidth={0}
      />
    </span>
  );
}

/**
 * Draws a ring over the avatar it sits beside, inside the positioned box the avatar's owner
 * provides: a halo masked to the band outside the avatar's own box, so nothing is painted on the
 * face, and the corner mark. Every edge follows the box's radius, so one overlay rings a square
 * and a circle alike. It is decoration, so assistive technology is told nothing of it.
 */
export function RingOverlay({ ring }: Readonly<{ ring: Ring }>) {
  const [stopA, stopB] = RING_STOPS[ring];
  return (
    <span
      aria-hidden="true"
      data-testid="avatar-ring"
      data-ring={ring}
      className="pointer-events-none absolute inset-0 rounded-[inherit]"
    >
      <span
        data-testid="ring-halo"
        className="absolute -inset-[2px] rounded-[inherit]"
        style={maskedRingStyle(ring, RING_WIDTH)}
      />
      {/* The mark's container, a layer of its own: `container-type: inline-size` makes a box's
          width stop depending on its contents, so it must be sized by the box it fills. */}
      <span className="@container absolute inset-0">
        <CornerMark stopA={stopA} stopB={stopB} />
      </span>
    </span>
  );
}

/** A ring known in advance, around an avatar: the preview of the ring being chosen. */
export function RingWrap({
  ring,
  shape = "circle",
  children,
}: Readonly<{
  ring: Ring | null;
  shape?: "square" | "circle";
  children: ReactNode;
}>) {
  if (ring === null) return <>{children}</>;
  return (
    <span className={decoratedAvatarClass(shape)}>
      {children}
      <RingOverlay ring={ring} />
    </span>
  );
}
