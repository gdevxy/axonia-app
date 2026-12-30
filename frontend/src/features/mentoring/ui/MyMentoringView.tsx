import { type ReactNode, useState } from "react";
import { Link, useParams } from "react-router-dom";

import { EmptyState } from "@/components/patterns/EmptyState";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PAGE_FRAME_LIST } from "@/components/patterns/page-frame";
import { PageHeader } from "@/components/patterns/PageHeader";
import { useMyMentoring } from "@/features/mentoring/api/use-mentoring";
import type {
  MyMentoring,
  PairingSummary,
  Proposal,
} from "@/features/mentoring/domain/mentoring";
import {
  mentoringPagePath,
  useJournalPath,
} from "@/features/mentoring/ui/mentoring-paths";
import {
  byNextMeeting,
  summitsOf,
  togetherOrdinal,
} from "@/features/mentoring/ui/my-mentoring/mentoring-groups";
import { MyProposals } from "@/features/mentoring/ui/my-mentoring/MyProposals";
import { Summits } from "@/features/mentoring/ui/my-mentoring/Summits";
import { TrailStrip } from "@/features/mentoring/ui/my-mentoring/TrailStrip";
import { failedToLoad } from "@/lib/failed-to-load";

function Section({
  title,
  children,
}: Readonly<{ title: string; children: ReactNode }>) {
  return (
    <section className="flex flex-col gap-4">
      <h2 className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]">
        {title}
      </h2>
      {children}
    </section>
  );
}

interface Arrival {
  arrivedId: number | null;
  onArrived: () => void;
}

function Pairings({
  title,
  pairings,
  mine,
  all,
  arrival,
  beside,
}: Readonly<{
  title: string;
  pairings: PairingSummary[];
  mine: MyMentoring;
  all: PairingSummary[];
  arrival: Arrival;
  /** Another list stands beside this one, so it keeps to a single column. */
  beside: boolean;
}>) {
  const pathOf = useJournalPath();
  if (pairings.length === 0) return null;
  return (
    <Section title={title}>
      <ul className={beside ? "flex flex-col" : PAGE_FRAME_LIST}>
        {byNextMeeting(pairings).map((pairing) => (
          <TrailStrip
            key={pairing.id}
            pairing={pairing}
            to={pathOf(pairing.id)}
            together={togetherOrdinal(pairing, all)}
            today={mine.today}
            arriving={pairing.id === arrival.arrivedId}
            onArrived={arrival.onArrived}
          />
        ))}
      </ul>
    </Section>
  );
}

/** `everyone` is every pairing in every community, so a pair's earlier walks count wherever they were. */
function Mentoring({
  mine,
  everyone,
}: Readonly<{ mine: MyMentoring; everyone: PairingSummary[] }>) {
  const [arrivedId, setArrivedId] = useState<number | null>(null);
  const arrival = { arrivedId, onArrived: () => setArrivedId(null) };
  const as = (role: PairingSummary["myRole"]) =>
    mine.ongoing.filter((pairing) => pairing.myRole === role);
  const mentors = as("MENTEE");
  const mentees = as("MENTOR");
  const both = mentors.length > 0 && mentees.length > 0;
  const shared = { mine, all: everyone, arrival, beside: both };
  return (
    <>
      <MyProposals mine={mine} onArrived={({ id }) => setArrivedId(id)} />
      {(mentors.length > 0 || mentees.length > 0) && (
        <div
          className={
            both ? "grid grid-cols-1 gap-12 lg:grid-cols-2" : undefined
          }
        >
          <Pairings title="My mentors" pairings={mentors} {...shared} />
          <Pairings title="My mentees" pairings={mentees} {...shared} />
        </div>
      )}
      {mine.ended.length > 0 && (
        <Section title="Summits">
          <Summits summits={summitsOf(mine.ended)} />
        </Section>
      )}
    </>
  );
}

/** An accepted proposal already shows as its pairing; inside a community, only that community's mentoring shows. */
function shown(mine: MyMentoring, slug: string | undefined): MyMentoring {
  const here = <T extends { communitySlug: string }>(items: T[]) =>
    slug === undefined
      ? items
      : items.filter((item) => item.communitySlug === slug);
  const open = (proposals: Proposal[]) =>
    here(proposals).filter((proposal) => proposal.status !== "ACCEPTED");
  return {
    ...mine,
    received: open(mine.received),
    sent: open(mine.sent),
    ongoing: here(mine.ongoing),
    ended: here(mine.ended),
  };
}

function Empty({ slug }: Readonly<{ slug: string | undefined }>) {
  return slug !== undefined ? (
    <EmptyState
      title="No mentoring in this community yet"
      description={
        <>
          Proposals and pairings appear here. Mentors and mentees are listed on
          the{" "}
          <Link
            to={mentoringPagePath(slug)}
            className="text-primary-ink font-medium underline underline-offset-2"
          >
            Mentoring page
          </Link>
          .
        </>
      }
    />
  ) : (
    <EmptyState
      title="No mentoring yet"
      description="Proposals and pairings appear here. Mentors and mentees are listed on a community’s Mentoring page."
    />
  );
}

function isEmpty(mine: MyMentoring): boolean {
  return (
    mine.received.length +
      mine.sent.length +
      mine.ongoing.length +
      mine.ended.length ===
    0
  );
}

/** Proposals and pairings across every community the member mentors or is mentored in, or of the one community it is opened in. */
export function MyMentoringView() {
  const { slug } = useParams();
  const query = useMyMentoring();
  const data = query.data === undefined ? undefined : shown(query.data, slug);
  return (
    <section className="flex flex-col gap-12">
      <PageHeader title="My mentoring" />
      {failedToLoad(query) && (
        <LoadFailed inline message="Could not load mentoring." query={query} />
      )}
      {data !== undefined && isEmpty(data) && <Empty slug={slug} />}
      {query.data !== undefined && data !== undefined && (
        <Mentoring
          mine={data}
          everyone={[...query.data.ongoing, ...query.data.ended]}
        />
      )}
    </section>
  );
}
