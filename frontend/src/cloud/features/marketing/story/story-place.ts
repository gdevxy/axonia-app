const CHAPTERS = [
  "ring",
  "loose",
  "session",
  "subject",
  "year",
  "facts",
  "start",
] as const;

export type ChapterName = (typeof CHAPTERS)[number];

export interface ChapterBox {
  readonly name: ChapterName;
  /** Distance of its upper edge from the top of the window. */
  readonly top: number;
  readonly height: number;
}

/**
 * How far down the window the top of a chapter may be when it takes over. The story's own chapters
 * lie over the end of the one before, so they change places while both hold still.
 */
const TAKES_OVER_AT: Partial<Record<ChapterName, number>> = {
  facts: 0.8,
  start: 0.5,
};
const PIXEL = 1;

/** Where the reader stands in the story: the chapter in view, and how much of it has been scrolled. */
export class StoryPlace {
  chapter: ChapterName = "ring";
  progress = 0;
  /** How far its end has risen above the foot of the window, in windows. */
  risen = 0;

  moveTo(boxes: readonly ChapterBox[], windowHeight: number): void {
    const box = boxes
      .filter(
        ({ name, top }) =>
          top <= windowHeight * (TAKES_OVER_AT[name] ?? 0) + PIXEL,
      )
      .at(-1);
    if (box === undefined) return;
    const travel = Math.max(1, box.height - windowHeight);
    this.chapter = box.name;
    this.progress = Math.min(1, Math.max(0, -box.top / travel));
    this.risen = Math.max(0, 1 - (box.top + box.height) / windowHeight);
  }
}
