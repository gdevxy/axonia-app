/**
 * The one frame a guild's pages and a member's own stand in: 1200px of content and the shell's own padding on either
 * side, so a step from page to page never moves the left edge.
 */
export const PAGE_FRAME = "max-w-[79rem]";

/** A list of short rows in that frame: two columns once each is wide enough to read, newest first across. */
export const PAGE_FRAME_LIST = "grid grid-cols-1 gap-x-12 lg:grid-cols-2";
