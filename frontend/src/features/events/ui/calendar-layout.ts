/**
 * The page frame's own width, centred in whatever room the page gives it. The controls, the
 * timeline, the month nav, the weekday row and the grid all take it, so the page reads as one block
 * and keeps the left edge of every other guild page.
 */
export const CALENDAR_BLOCK = "mx-auto w-full max-w-[1200px]";

/**
 * The grid takes what the window has left under it, shared evenly by its weeks, so a month is seen
 * whole. It is a minimum: weeks with more sessions than fit still grow. The room is the page above
 * the grid and the gap below it, and on a tablet the bar of tabs as well.
 */
export const MONTH_FILLS_WINDOW =
  "md:auto-rows-fr md:min-h-[max(26rem,calc(100dvh_-_var(--notice-room,0px)_-_var(--around-month)))] md:[--around-month:25rem] lg:[--around-month:18.25rem] lg:-mb-12";

/** Half the grid, plus the gutter between it and the panel. */
const HALF_PLUS_GUTTER = 616;
const PANEL_WIDTH = 384;

/**
 * Where the session panel stands, measured against the full width the page gives the calendar,
 * which is wider than the calendar itself.
 *
 * The first term puts the panel hard against the grid's right edge with a gutter. The second keeps
 * it inside the page. `min` takes whichever is further left, so a page with room stands the panel
 * beside the grid and a narrower one lets it overlap the last columns rather than run off the edge
 * - with no breakpoint needed to tell the two apart, and no width at which the page scrolls
 * sideways.
 */
export const PANEL_LEFT = `min(calc(50% + ${HALF_PLUS_GUTTER}px), calc(100% - ${PANEL_WIDTH}px))`;
