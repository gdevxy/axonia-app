import { type RefObject, useLayoutEffect, useState } from "react";

/** How far a page may move before its reader has plainly found out that it does. */
const MOVED = 24;

/** The way down: on the edge of what follows, waiting above it at the window's lower edge, or not
 *  needed, because the page has moved or has nothing more to show. */
export type Way = "there" | "waiting" | "gone";

function wayOf(main: HTMLElement, hint: HTMLElement, next: HTMLElement): Way {
  const more = main.scrollHeight - main.clientHeight > MOVED;
  if (!more || main.scrollTop >= MOVED) return "gone";
  const short =
    next.getBoundingClientRect().top - hint.getBoundingClientRect().bottom;
  return short > 1 ? "waiting" : "there";
}

/** Whether more of the page waits below and nobody has gone there yet, and where to say so. */
export function usePageGoesOn(
  hint: RefObject<HTMLElement | null>,
  next: RefObject<HTMLElement | null>,
): Way {
  const [way, setWay] = useState<Way>("gone");
  useLayoutEffect(() => {
    const from = hint.current;
    const to = next.current;
    const main = from?.closest("main") ?? null;
    if (main === null || from === null || to === null) return undefined;
    const read = () => setWay(wayOf(main, from, to));
    read();
    main.addEventListener("scroll", read, { passive: true });
    const sized = new ResizeObserver(read);
    sized.observe(main);
    for (const child of main.children) sized.observe(child);
    if (from.parentElement !== null) sized.observe(from.parentElement);
    return () => {
      main.removeEventListener("scroll", read);
      sized.disconnect();
    };
  }, [hint, next]);
  return way;
}
