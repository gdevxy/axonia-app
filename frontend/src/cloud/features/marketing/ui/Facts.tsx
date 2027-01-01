import type { ReactNode } from "react";

import { GitHubMark } from "@/cloud/components/ui/GitHubMark";

import { SOURCE_URL, WHAT_IT_DOES_ID } from "../marketing-links";

interface Fact {
  readonly title: string;
  readonly text: ReactNode;
}

const LINK =
  "text-foreground decoration-primary focus-visible:ring-focus-ring rounded-sm font-medium underline decoration-2 underline-offset-4 outline-none focus-visible:ring-2";

function SourceLink() {
  return (
    <>
      {" "}
      <a
        href={SOURCE_URL}
        rel="noopener"
        className={`${LINK} whitespace-nowrap`}
      >
        <GitHubMark className="mr-1.5 inline-block size-[1.05em] align-[-0.14em]" />
        The code is public
      </a>
      .
    </>
  );
}

const CARED_FOR: readonly Fact[] = [
  {
    title: "Sessions that happen",
    text: "A series sets the rhythm. Free places are open to every member, and ten minutes are enough, so the evening does not hang on one organizer.",
  },
  {
    title: "A library that grows with the sessions",
    text: "Recordings, slides, notes and decisions stay with the talk they belong to, and one search finds them years later.",
  },
  {
    title: "People who know",
    text: "Every subject shows who knows it, who takes questions and how many would like to learn it. Thanks reach the people who shared.",
  },
  {
    title: "A guild that knows how it is doing",
    text: "Whether sessions happen, how many people carry them and what would help next, in plain figures a sponsor can read too.",
  },
];

const WAYS: readonly Fact[] = [
  {
    title: "Open to all",
    text: "Listed in Discover, for everybody who shares the craft. Joining takes one click.",
  },
  {
    title: "For one company",
    text: "Private to one company, with room for many communities. Colleagues join by link, and a company login can come later.",
  },
  {
    title: "On own servers",
    text: (
      <>
        The same axonia inside a company network, with no guild data sent back.
        <SourceLink />
      </>
    ),
  },
];

const HEADING =
  "font-display text-[clamp(2.25rem,4.4vw,4.25rem)] leading-[1.02] font-semibold tracking-[-0.04em] text-balance";

function FactList({
  id,
  heading,
  facts,
}: Readonly<{ id?: string; heading: string; facts: readonly Fact[] }>) {
  return (
    <section id={id} className="scroll-mt-28">
      <h2 className={HEADING}>{heading}</h2>
      <dl className="mt-10 sm:mt-14">
        {facts.map(({ title, text }) => (
          <div
            key={title}
            className="border-border grid grid-cols-1 gap-x-12 gap-y-2 border-t py-6 md:grid-cols-[minmax(0,1fr)_minmax(0,1.25fr)] md:py-8"
          >
            <dt className="font-display text-2xl leading-tight font-semibold tracking-[-0.025em] md:text-3xl">
              {title}
            </dt>
            <dd className="text-muted-foreground max-w-[58ch] text-base md:text-lg">
              {text}
            </dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

/** What axonia does, for whom and where it runs, told on plain ground. */
export function Facts() {
  return (
    <section data-chapter="facts" className="bg-background relative">
      <div className="flex max-w-[90rem] flex-col gap-28 px-5 py-24 sm:px-[5vw] md:gap-40 md:py-36">
        <FactList
          id={WHAT_IT_DOES_ID}
          heading="Less to organize, more to share"
          facts={CARED_FOR}
        />
        <FactList id="ways" heading="Three ways to run a guild" facts={WAYS} />
        <section>
          <h2 className={HEADING}>Assistants are members too</h2>
          <p className="text-muted-foreground mt-6 max-w-[62ch] text-lg md:text-xl">
            Any AI assistant that speaks MCP can connect. It files a recording,
            takes a free place or looks up an old decision as the person who
            connected it, only with the rights that person ticked. Every call is
            recorded, and access can be ended at any time.
          </p>
        </section>
      </div>
    </section>
  );
}
