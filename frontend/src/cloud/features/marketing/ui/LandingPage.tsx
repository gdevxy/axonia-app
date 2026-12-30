import { useEffect, useRef } from "react";

import { NerveVeil } from "@/components/nerve/NerveVeil";

import type { ChapterName } from "../story/story-place";
import { useStaged, useStory } from "../story/use-story";
import { Facts } from "./Facts";
import { MarketingFooter } from "./MarketingFooter";
import { MarketingTopBar } from "./MarketingTopBar";
import { Scraps } from "./Scraps";
import { ClosingChapter, OpeningChapter, StoryChapters } from "./StoryChapters";

const UNDER = new Set<ChapterName>(["ring", "loose", "session"]);
const ABOVE = new Set<ChapterName>(["subject", "year"]);

/**
 * The public front door. With a picture to draw, the words hold still while a guild's year passes
 * behind them; without one it is the same page, read from top to bottom.
 */
export function LandingPage() {
  const root = useRef<HTMLDivElement>(null);
  const staged = useStaged();
  const chapter = useStory(root, staged);
  const stage = { staged, current: chapter };

  useEffect(() => {
    document.title = "axonia · what a guild learns stays alive";
  }, []);

  return (
    <div ref={root} className="text-foreground min-h-dvh">
      <MarketingTopBar
        showStart={chapter !== "ring" && chapter !== "start"}
        overText={!staged || chapter === "facts"}
      />
      <NerveVeil side="under" shown={UNDER.has(chapter)} />
      <NerveVeil side="above" shown={ABOVE.has(chapter)} />
      <main>
        <OpeningChapter stage={stage} />
        {staged && <Scraps chapter={chapter} />}
        <StoryChapters stage={stage} />
        <Facts />
        <ClosingChapter stage={stage} />
      </main>
      <MarketingFooter />
    </div>
  );
}
