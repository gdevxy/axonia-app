import { describe, expect, it } from "vitest";

import { StoryPlace } from "./story-place";

const WINDOW = 900;

describe("the reader's place in the story", () => {
  it("changes only once the next chapter lies over the whole window", () => {
    // given
    const place = new StoryPlace();

    const scrolledTo = (y: number) => {
      place.moveTo(
        [
          { name: "ring", top: -y, height: 1800 },
          { name: "loose", top: 900 - y, height: 1800 },
        ],
        WINDOW,
      );
      return place.chapter;
    };

    // when / then
    expect(scrolledTo(600)).toBe("ring");
    expect(scrolledTo(900)).toBe("loose");
    expect(place.progress).toBe(0);
  });

  it("lets the plain facts take over as soon as they rise into the window", () => {
    // given
    const place = new StoryPlace();

    // when
    place.moveTo(
      [
        { name: "year", top: -1000, height: 1400 },
        { name: "facts", top: 700, height: 1700 },
      ],
      WINDOW,
    );

    // then
    expect(place.chapter).toBe("facts");
  });

  it("counts how much of a chapter has been scrolled, and never past its end", () => {
    // given
    const place = new StoryPlace();

    // when
    place.moveTo([{ name: "loose", top: -400, height: 1700 }], WINDOW);
    const halfway = place.progress;
    place.moveTo([{ name: "loose", top: -1250, height: 1700 }], WINDOW);

    // then
    expect(halfway).toBe(0.5);
    expect(place.progress).toBe(1);
    expect(place.risen).toBe(0.5);
  });

  it("stays where it was while no chapter has arrived", () => {
    // given
    const place = new StoryPlace();

    // when
    place.moveTo([{ name: "start", top: 5000, height: 900 }], WINDOW);

    // then
    expect(place.chapter).toBe("ring");
  });
});
