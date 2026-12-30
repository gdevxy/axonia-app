import { PAGE_FRAME } from "@/components/patterns/page-frame";

const WHOLE_WIDTH = "max-w-[2048px]";

/**
 * The pages that leave the frame. The home and the subjects draw a picture that fills the screen,
 * and their words align with the bar, as does every other place of the subjects, so the row that
 * leads between them never moves. The schedule centres its own columns at the frame's width and
 * keeps the room beside them for the panel a chip opens.
 */
const WIDE_PAGES = /^(schedule|learning|expertise(\/.+)?)?$/;

function pageOf(pathname: string): string {
  const [, , ...page] = pathname.split("/").filter(Boolean);
  return page.join("/");
}

/** The subjects' search is a list to read, at the same address as their picture. */
function isSubjectSearch(page: string, search: string): boolean {
  return (
    page === "expertise" && new URLSearchParams(search).get("view") === "search"
  );
}

/**
 * Content max-width for the community shell's <main>, by address. Every page stands in the one
 * frame unless it is named above, so no page chooses its own; `contentMeasureClass` holds what is
 * read inside it to a readable width. Pure so it is unit-testable without rendering the shell.
 */
export function contentMaxWidthClass(pathname: string): string {
  const page = pageOf(pathname);
  return WIDE_PAGES.test(page) ? WHOLE_WIDTH : PAGE_FRAME;
}

/** How wide the content of a page to read runs, from its left edge; none fills the width it stands in. */
export function contentMeasureClass(
  pathname: string,
  search = "",
): string | undefined {
  const page = pageOf(pathname);
  if (page.startsWith("expertise/subjects/") || isSubjectSearch(page, search))
    return "max-w-[75rem]";
  if (page === "expertise/curation" || page === "learning") return "max-w-4xl";
  return /^(edit|look-and-feel|settings\/.+)$/.test(page)
    ? "max-w-3xl"
    : undefined;
}
