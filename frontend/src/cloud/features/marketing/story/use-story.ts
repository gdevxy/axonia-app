import {
  type RefObject,
  useEffect,
  useMemo,
  useState,
  useSyncExternalStore,
} from "react";

import {
  useNerve,
  useNerveFadesWithWindow,
} from "@/components/nerve/use-nerve";
import { useMediaQuery } from "@/lib/use-media-query";
import { hasFastWebGl2 } from "@/lib/webgl-support";

import { STORY } from "./story-data";
import { framingAt, VIEWS } from "./story-frame";
import { type ChapterBox, type ChapterName, StoryPlace } from "./story-place";

const neverChanges = () => () => {};

/** Whether the page is told over a moving picture. Without one, or with reduced motion, it is a page to read. */
export function useStaged(): boolean {
  const drawable = useSyncExternalStore(
    neverChanges,
    hasFastWebGl2,
    () => false,
  );
  const still = useMediaQuery("(prefers-reduced-motion: reduce)");
  return drawable && !still;
}

function boxesIn(root: HTMLElement): ChapterBox[] {
  return Array.from(
    root.querySelectorAll<HTMLElement>("[data-chapter]"),
    (section) => {
      const { top, height } = section.getBoundingClientRect();
      return { name: section.dataset.chapter as ChapterName, top, height };
    },
  );
}

/** Follows the reader through the chapters inside `root` and moves the picture along. */
export function useStory(
  root: RefObject<HTMLElement | null>,
  staged: boolean,
): ChapterName {
  const [place] = useState(() => new StoryPlace());
  const [chapter, setChapter] = useState<ChapterName>("ring");

  useNerveFadesWithWindow(!staged);

  useEffect(() => {
    if (!staged) return undefined;
    const follow = () => {
      const { current } = root;
      if (current === null) return;
      place.moveTo(boxesIn(current), window.innerHeight);
      current.style.setProperty("--progress", String(place.progress));
      current.style.setProperty("--risen", String(place.risen));
      setChapter(place.chapter);
    };
    follow();
    window.addEventListener("scroll", follow, { passive: true });
    window.addEventListener("resize", follow);
    return () => {
      window.removeEventListener("scroll", follow);
      window.removeEventListener("resize", follow);
    };
  }, [root, staged, place]);

  useNerve(
    useMemo(
      () => ({
        data: STORY,
        view: VIEWS[chapter],
        highlight: null,
        steer: (viewport) => framingAt(place, viewport),
      }),
      [chapter, place],
    ),
  );

  return chapter;
}
