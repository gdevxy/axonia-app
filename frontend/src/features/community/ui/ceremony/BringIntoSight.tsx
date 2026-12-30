import { type RefObject, useEffect, useLayoutEffect } from "react";

function bring(target: RefObject<HTMLElement | null>) {
  target.current?.scrollIntoView({ block: "center", behavior: "instant" });
}

/** The card stands at the foot of the first screen or below it, so a ceremony that ends on it
 *  brings it into sight first. Rendered ahead of the ceremony: its effect runs before the stage
 *  measures the card. A shell mounted in the same pass then puts its page back at the top, which
 *  the second look undoes. */
export function BringIntoSight({
  target,
}: Readonly<{ target: RefObject<HTMLElement | null> }>) {
  useLayoutEffect(() => bring(target), [target]);
  useEffect(() => bring(target), [target]);
  return null;
}
