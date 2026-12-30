import { act, render, screen } from "@testing-library/react";
import type { ReactElement } from "react";
import { describe, expect, it } from "vitest";

import {
  glide,
  type Pose,
  poseFor,
  type Viewport,
  viewProjection,
} from "@/components/nerve/camera";
import { weave } from "@/components/nerve/nerve-data";
import { NerveStore } from "@/components/nerve/nerve-store";
import { COLUMN_STEP } from "@/components/nerve/shaders";
import { NerveContext } from "@/components/nerve/use-nerve";

import { STORY } from "../story/story-data";
import { framingAt, VIEWS } from "../story/story-frame";
import type { ChapterName } from "../story/story-place";
import { FollowedTalks } from "./FollowedTalks";
import { SubjectNames } from "./SubjectNames";

const WOVEN = weave(STORY, COLUMN_STEP);
const STEPS = Array.from({ length: 34 }, (_, step) => step / 33);
const WINDOWS: readonly Viewport[] = [
  { width: 1440, height: 900 },
  { width: 1024, height: 768 },
  { width: 768, height: 1024 },
  { width: 412, height: 860 },
  { width: 360, height: 740 },
];

const poseAt = (
  chapter: ChapterName,
  progress: number,
  viewport: Viewport,
) => ({
  ...poseFor(VIEWS[chapter], WOVEN, viewport),
  ...framingAt({ chapter, progress, risen: 0 }, viewport),
});

function drawer(labels: ReactElement) {
  const store = new NerveStore();
  render(<NerveContext value={store}>{labels}</NerveContext>);
  return (pose: Pose, viewport: Viewport) => {
    const { focusX, eyeX, eyeY, eyeZ, targetY } = pose;
    const matrix = viewProjection(
      [focusX + eyeX, eyeY, eyeZ],
      [focusX, targetY, 0],
      viewport.width / viewport.height,
    );
    act(() => store.emitFrame({ matrix, pose, viewport }, WOVEN));
  };
}

const visible = () =>
  Array.from(document.querySelectorAll<HTMLElement>('[data-reached="true"]'));

function outside(widthOf: (label: HTMLElement) => number, viewport: Viewport) {
  return visible().filter((label) => {
    const [left = NaN, top = NaN] = Array.from(
      label.style.transform.split(/[(,]/).filter((part) => part.includes("px")),
      (part) => Number.parseFloat(part),
    );
    const inside =
      left >= 0 &&
      left + widthOf(label) <= viewport.width &&
      top >= 0 &&
      top <= viewport.height;
    return !inside;
  });
}

const cardOrMonth = (label: HTMLElement) => (label.matches("li") ? 208 : 116);

describe.each(WINDOWS)("the labels in a window of $width", (viewport) => {
  it("keeps every talk and month inside while the subject grows", () => {
    // given
    const draw = drawer(<FollowedTalks staged shown />);

    for (const progress of STEPS) {
      // when
      draw(poseAt("subject", progress, viewport), viewport);

      // then
      expect(visible().length).toBeGreaterThan(0);
      expect(outside(cardOrMonth, viewport)).toEqual([]);
    }
  });

  it("keeps them inside while the picture arrives from the chapter before", () => {
    // given
    const draw = drawer(<FollowedTalks staged shown />);
    const before = poseAt("session", 1, viewport);
    const after = poseAt("subject", 0, viewport);

    for (const share of STEPS) {
      // when
      draw(glide(before, after, share), viewport);

      // then
      expect(outside(cardOrMonth, viewport)).toEqual([]);
    }
  });

  it("shows a grown thread and its month as soon as the subject arrives", () => {
    // given
    const draw = drawer(<FollowedTalks staged shown />);

    // when
    draw(poseAt("subject", 0, viewport), viewport);

    // then
    expect(
      screen.getByText("April", { selector: "[data-reached=true]" }),
    ).toBeInTheDocument();
  });

  it("keeps the names of the subjects inside", () => {
    // given
    const draw = drawer(<SubjectNames staged shown />);

    // when
    draw(poseAt("year", 0, viewport), viewport);

    // then
    expect(visible()).toHaveLength(STORY.strands.length);
    expect(outside(() => 0, viewport)).toEqual([]);
  });
});
