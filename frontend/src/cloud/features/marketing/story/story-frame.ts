import {
  isNarrow,
  type NerveView,
  type Pose,
  poseFor,
  project,
  type Viewport,
  viewProjection,
} from "@/components/nerve/camera";
import { weave } from "@/components/nerve/nerve-data";
import { COLUMN_STEP } from "@/components/nerve/shaders";

import { FOLLOWED_SUBJECT, LAST_SESSION, STORY } from "./story-data";
import type { ChapterName, StoryPlace } from "./story-place";

/** Just past the last session, so a grown strand shows no growing tip. */
export const FULL_YEAR = LAST_SESSION * COLUMN_STEP + 16;
/** Late enough in the year that the subject already has a past when its words are read. */
const FIRST_SEEN = 7 * COLUMN_STEP;
/** The width of Tailwind's `lg`, where the words move beside the picture. */
const STACKED_BELOW = 1024;
const WOVEN = weave(STORY, COLUMN_STEP);
/** Where on a phone the growing end stays, as a share of the width, while its past moves out. */
const TIP_AT = 0.6;
/** What the words of a chapter need at the top of a phone. */
const WORDS = { from: 0.13, height: 215 };

export const VIEWS: Readonly<Record<ChapterName, NerveView>> = {
  ring: { kind: "ring" },
  loose: { kind: "loose" },
  session: { kind: "near", column: LAST_SESSION },
  subject: { kind: "strand", strand: FOLLOWED_SUBJECT },
  year: { kind: "whole" },
  facts: { kind: "ring" },
  start: { kind: "ring" },
};

const between = (from: number, to: number, share: number) =>
  from + (to - from) * share;

function eased(progress: number, from: number, to: number): number {
  const share = Math.min(1, Math.max(0, (progress - from) / (to - from)));
  return share * share * (3 - 2 * share);
}

interface Moment {
  readonly progress: number;
  readonly risen: number;
  readonly viewport: Viewport;
  readonly narrow: boolean;
  /** Whether the words stand under the picture instead of beside it. */
  readonly stacked: boolean;
}

type Framing = (moment: Moment) => Partial<Pose>;

/** Steps back far enough for the first and the last talk of the subject to be in the window. */
function wholeSubject(viewport: Viewport): Partial<Pose> {
  const { eyeZ } = poseFor(VIEWS.subject, WOVEN, viewport);
  return { eyeZ: eyeZ * 1.4, shiftX: -0.09, width: 0.065 };
}

function followedShift(viewport: Viewport, grown: number): number {
  const pose = poseFor(VIEWS.subject, WOVEN, viewport);
  const { focusX, eyeX, eyeY, eyeZ, targetY } = pose;
  const matrix = viewProjection(
    [focusX + eyeX, eyeY, eyeZ],
    [focusX, targetY, 0],
    viewport.width / viewport.height,
  );
  const tip = Math.min(grown, LAST_SESSION * COLUMN_STEP) * WOVEN.spread;
  const { x } = project({ matrix, pose, viewport }, tip, targetY);
  return pose.shiftX + 2 * (TIP_AT - x / viewport.width);
}

function yearUnderWords(viewport: Viewport): Partial<Pose> {
  const { height } = viewport;
  const room = { top: WORDS.from * height + WORDS.height, bottom: height - 16 };
  const { eyeZ, shiftX, shiftY } = poseFor(
    { kind: "whole", room },
    WOVEN,
    viewport,
  );
  return { eyeZ, shiftX, shiftY };
}

const ringAroundTheEnd: Framing = ({ progress, risen, narrow }) => ({
  eyeZ: narrow ? 12.2 : 6.35,
  shiftX: 0,
  shiftY: (narrow ? 0.02 : -0.02) + 2 * risen,
  tilt: 0.35,
  loose: between(0.9, 0, eased(progress, 0, 0.45)),
  gain: 0.085,
});

const FRAMINGS: Readonly<Record<ChapterName, Framing>> = {
  ring: ({ progress, stacked }) => ({
    eyeZ: stacked ? 12.2 : 7.9,
    shiftX: stacked ? 0 : 0.42,
    shiftY: stacked ? 0.36 : 0,
    loose: between(0, 0.85, eased(progress, 0.05, 1)),
    gain: between(0.085, 0.06, progress),
  }),
  loose: ({ stacked }) => ({
    eyeZ: stacked ? 15 : 9.5,
    shiftX: stacked ? 0 : 0.28,
    aperture: 2,
    gain: 0.15,
  }),
  session: ({ progress }) => ({
    loose: between(1, 0, eased(progress, 0, 0.55)),
  }),
  subject: ({ progress, narrow, viewport }) => {
    const grown = between(FIRST_SEEN, FULL_YEAR, Math.min(1, progress / 0.85));
    return narrow
      ? {
          shiftY: -0.25,
          grown,
          gain: 0.5,
          shiftX: followedShift(viewport, grown),
        }
      : { shiftY: -0.26, grown, ...wholeSubject(viewport) };
  },
  year: ({ narrow, viewport, viewport: { width, height } }) =>
    narrow
      ? yearUnderWords(viewport)
      : { shiftY: -0.3, eyeZ: Math.max(151, (274 * height) / width) },
  facts: (moment) => ringAroundTheEnd({ ...moment, progress: 0, risen: 0 }),
  start: ringAroundTheEnd,
};

/** What the story changes about a chapter's view at this point of it. */
export function framingAt(
  {
    chapter,
    progress,
    risen,
  }: Pick<StoryPlace, "chapter" | "progress" | "risen">,
  viewport: Viewport,
): Partial<Pose> {
  return {
    grown: FULL_YEAR,
    ...FRAMINGS[chapter]({
      progress,
      risen,
      viewport,
      narrow: isNarrow(viewport),
      stacked: viewport.width < STACKED_BELOW,
    }),
  };
}
