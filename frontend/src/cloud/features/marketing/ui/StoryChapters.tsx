import { Button, buttonClass } from "@/components/ui/Button";

import { useMarketingActions } from "../marketing-actions";
import { WHAT_IT_DOES_ID } from "../marketing-links";
import {
  Chapter,
  type ChapterStage,
  SENTENCE,
  SUBTITLE,
  TITLE,
} from "./Chapter";
import { FollowedTalks } from "./FollowedTalks";
import { SubjectNames } from "./SubjectNames";

type InStage = Readonly<{ stage: ChapterStage }>;

export function OpeningChapter({ stage }: InStage) {
  const { startFree } = useMarketingActions();
  return (
    <Chapter
      name="ring"
      stage={stage}
      placement="beside"
      travel="min-h-[200svh]"
      still="min-h-svh justify-end pb-[11svh] lg:justify-center lg:pb-0"
    >
      <h1 className={TITLE}>What a guild learns stays alive</h1>
      <p className={SENTENCE}>
        axonia is the home of a software engineering Community of Practice. It
        plans the sessions, keeps what was said and ties it to everything
        before.
      </p>
      <div className="mt-8 flex flex-wrap gap-3">
        <Button size="lg" onPress={startFree}>
          Start a guild
        </Button>
        <a
          href={`#${WHAT_IT_DOES_ID}`}
          className={buttonClass("outline", "lg")}
        >
          What it does
        </a>
      </div>
      <p className="text-muted-foreground mt-4 text-sm">
        Free. A Google or GitHub account is enough.
      </p>
    </Chapter>
  );
}

export function StoryChapters({ stage }: InStage) {
  return (
    <>
      <Chapter name="loose" stage={stage} placement="under">
        <h2 className={SUBTITLE}>
          Thursday was brilliant. By Monday it is gone
        </h2>
        <p className={SENTENCE}>
          The recording sits in a chat, the slides on a laptop and the decision
          in one head. Half a year later the same question comes up again.
        </p>
      </Chapter>
      <Chapter name="session" stage={stage} placement="under">
        <h2 className={SUBTITLE}>A session pulls the threads together</h2>
        <p className={SENTENCE}>
          Talks, recordings, slides, decisions and follow-ups meet in one place,
          credited to the people who brought them.
        </p>
      </Chapter>
      <Chapter
        name="subject"
        stage={stage}
        placement="above"
        travel="min-h-[380svh]"
        figure={
          <FollowedTalks
            staged={stage.staged}
            shown={stage.current === "subject"}
          />
        }
      >
        <h2 className={SUBTITLE}>Every subject keeps its thread</h2>
        <p className={SENTENCE}>
          Testing came up five times in a year. One click shows all of it, from
          the first talk to the next.
        </p>
      </Chapter>
      <Chapter
        name="year"
        stage={stage}
        placement="above"
        figure={
          <SubjectNames
            staged={stage.staged}
            shown={stage.current === "year"}
          />
        }
      >
        <h2 className={SUBTITLE}>
          After a year, a guild sees what it is made of
        </h2>
        <p className={SENTENCE}>
          Weekly or monthly, each session adds new fibres. Busy subjects shine,
          quiet ones ask for a talk.
        </p>
      </Chapter>
    </>
  );
}

export function ClosingChapter({ stage }: InStage) {
  const { startFree } = useMarketingActions();
  return (
    <Chapter
      name="start"
      stage={stage}
      placement="inside"
      travel="min-h-[180svh]"
      waits
      still="items-center py-28 text-center"
    >
      <h2 className="font-display text-[clamp(1.875rem,3.1vw,3.125rem)] leading-[1.05] font-semibold tracking-[-0.04em] text-balance">
        The next session is a good first one
      </h2>
      <p className="text-muted-foreground mt-4 text-base">
        Free, without a paid version.
      </p>
      <Button size="lg" onPress={startFree} className="mt-6">
        Start a guild
      </Button>
    </Chapter>
  );
}
