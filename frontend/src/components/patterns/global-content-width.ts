import { PAGE_FRAME } from "@/components/patterns/page-frame";

/**
 * Content max-width for the global shell's <main>, by route. A member's own pages stand in the
 * frame they get inside a community; the few forms left read at the reading width. The communities
 * lobby takes the whole content area: the names of its strands stand at the window's edge, and the
 * page keeps its own wide column for the shelves of four cards.
 */
export function globalContentMaxWidthClass(pathname: string): string {
  if (/^\/communities\/?$/.test(pathname)) return "max-w-none";
  return pathname.startsWith("/me/") ? PAGE_FRAME : "max-w-3xl";
}
