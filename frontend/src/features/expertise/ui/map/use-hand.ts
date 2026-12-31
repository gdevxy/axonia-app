import { type PointerEvent, useRef } from "react";

/** Under this a press is a click whose hand wandered. */
const SLOP = 5;

interface Point {
  readonly x: number;
  readonly y: number;
}

export interface Hand {
  /** One finger or the mouse went this far. */
  readonly onDrag: (dx: number, dy: number) => void;
  /** Two fingers went this much further apart. */
  readonly onPinch: (factor: number) => void;
  readonly onHold?: (held: boolean) => void;
  /** A press that moved nothing was let go. */
  readonly onTap?: (event: PointerEvent<HTMLElement>) => void;
}

const pointOf = (event: PointerEvent<HTMLElement>): Point => ({
  x: event.clientX,
  y: event.clientY,
});

function spreadOf(points: ReadonlyMap<number, Point>): number | null {
  const [a, b, ...more] = [...points.values()];
  return a === undefined || b === undefined || more.length > 0
    ? null
    : Math.hypot(a.x - b.x, a.y - b.y);
}

/** Reads what a hand does to a picture: drag it, pinch it, or tap something in it. */
export function useHand({ onDrag, onPinch, onHold, onTap }: Hand) {
  const points = useRef(new Map<number, Point>());
  const moved = useRef(false);

  function starts(event: PointerEvent<HTMLElement>, by: Point): boolean {
    if (moved.current) return true;
    if (Math.hypot(by.x, by.y) < SLOP) return false;
    moved.current = true;
    // Only now: a press captured at once would take the click away from the knot under it.
    event.currentTarget.setPointerCapture?.(event.pointerId);
    onHold?.(true);
    return true;
  }

  function letGo(event: PointerEvent<HTMLElement>) {
    if (!points.current.delete(event.pointerId)) return false;
    if (points.current.size === 0) onHold?.(false);
    return true;
  }

  return {
    /** Whether the last press moved the picture, so where it ended picks nothing. */
    moved: () => moved.current,
    handlers: {
      onPointerDown(event: PointerEvent<HTMLElement>) {
        if (event.button !== 0) return;
        points.current.set(event.pointerId, pointOf(event));
        moved.current = points.current.size > 1;
        if (moved.current) onHold?.(true);
      },
      onPointerMove(event: PointerEvent<HTMLElement>) {
        const from = points.current.get(event.pointerId);
        if (from === undefined) return;
        // A button let go outside the picture is never told, so a mouse that comes back without one has let go.
        if (event.pointerType === "mouse" && event.buttons === 0) {
          letGo(event);
          return;
        }
        const to = pointOf(event);
        const by = { x: to.x - from.x, y: to.y - from.y };
        if (!starts(event, by)) return;
        const before = spreadOf(points.current);
        points.current.set(event.pointerId, to);
        const after = spreadOf(points.current);
        if (before !== null && after !== null && before > 0)
          onPinch(after / before);
        else if (points.current.size === 1) onDrag(by.x, by.y);
      },
      onPointerUp(event: PointerEvent<HTMLElement>) {
        if (letGo(event) && !moved.current) onTap?.(event);
      },
      onPointerCancel: letGo,
    },
  };
}
