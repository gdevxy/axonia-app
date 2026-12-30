import { Link } from "react-router-dom";

import { AnimatedCount } from "@/components/ui/AnimatedCount";
import { SectionCard } from "@/components/ui/SectionCard";
import { Skeleton } from "@/components/ui/Skeleton";
import { useMembers } from "@/features/community/api/use-membership";
import { joinedSince } from "@/features/community/domain/membership";
import {
  useLastHeldSession,
  useSessionsHeldSince,
} from "@/features/events/api/use-sessions";
import { useTopics } from "@/features/events/api/use-topics";
import {
  distinctPresenters,
  type Session,
  slotCount,
} from "@/features/events/domain/session";
import { useArtifacts } from "@/features/knowledge/api/use-artifacts";
import { relativeTime, startOfMonthIso, startOfQuarterIso } from "@/lib/period";
import { plural, pluralWord } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";

/** null renders a loading skeleton; "-" is the degraded/error value; a number/string is the live value. */
type VitalValue = number | string | null;

const NO_VALUE = "-";

/** The noun a figure reads with: singular beside a 1, plural beside anything else or no number. */
function nounFor(value: VitalValue | undefined, noun: string): string {
  return pluralWord(typeof value === "number" ? value : 0, noun);
}

interface VitalProps {
  label: string;
  /** Undefined draws no figure at all. */
  value?: VitalValue | undefined;
  detail?: string | undefined;
  /** A positive change rendered green before the detail, as "+5". */
  delta?: number | undefined;
  to: string;
}

function VitalCount({ value }: Readonly<{ value: VitalValue }>) {
  if (value === null) {
    return <Skeleton className="h-9 w-14" />;
  }
  if (typeof value === "number") {
    return (
      <AnimatedCount
        value={value}
        className="font-display text-foreground block text-4xl leading-none font-semibold tracking-[-0.03em] tabular-nums"
      />
    );
  }
  return (
    <span className="font-display text-foreground block text-4xl leading-none font-semibold tracking-[-0.03em] tabular-nums">
      {value}
    </span>
  );
}

function Vital({ label, value, detail, delta, to }: Readonly<VitalProps>) {
  return (
    <Link
      to={to}
      className="group focus-visible:ring-focus-ring block min-w-0 rounded-md outline-none focus-visible:ring-2"
    >
      {value !== undefined && <VitalCount value={value} />}
      <span className="text-foreground mt-1.5 block text-base leading-snug font-semibold group-hover:underline group-hover:underline-offset-4">
        {label}
      </span>
      {detail && (
        <span className="text-muted-foreground mt-0.5 block text-sm">
          {delta !== undefined && (
            <span className="text-success-ink font-semibold">+{delta} </span>
          )}
          {detail}
        </span>
      )}
    </Link>
  );
}

interface CountQuery {
  isPending: boolean;
  isError: boolean;
  data: { totalElements: number } | undefined;
}

function countOf(query: CountQuery): VitalValue {
  if (query.isPending) {
    return null;
  }
  return query.isError ? NO_VALUE : (query.data?.totalElements ?? NO_VALUE);
}

const UNAVAILABLE = "Unavailable right now";

interface Annotation {
  delta?: number;
  detail?: string;
}

/** A month with nothing in it says so in words: a green "+0" reads as growth. */
function thisMonth(count: number, verb: string): Annotation {
  return count === 0
    ? { detail: `None ${verb} this month` }
    : { delta: count, detail: `${verb} this month` };
}

function libraryVitalAnnotation(
  library: CountQuery,
  libraryThisMonth: CountQuery,
): Annotation {
  if (library.isError) {
    return { detail: UNAVAILABLE };
  }
  if (libraryThisMonth.data) {
    return thisMonth(libraryThisMonth.data.totalElements, "added");
  }
  return {};
}

/**
 * Signs-of-life vitals about the community as a whole, never individuals
 * ranked against each other. Each vital owns its loading/error state so one
 * slow context degrades to a dash instead of blanking the rail.
 */
export function CommunityPulse({
  slug,
  memberCount,
}: Readonly<{ slug: string; memberCount: number }>) {
  const now = useNow();
  const monthStart = startOfMonthIso(now);
  const quarterStart = startOfQuarterIso(now);
  const base = `/communities/${slug}`;

  const backlog = useTopics(slug, { status: "PROPOSED", page: 0, size: 1 });
  const library = useArtifacts(slug, { page: 0, size: 1 });
  const libraryThisMonth = useArtifacts(slug, {
    page: 0,
    size: 1,
    from: monthStart,
  });
  const members = useMembers(slug, { page: 0, size: 100 });
  const lastSession = useLastHeldSession(slug);
  const heldThisQuarter = useSessionsHeldSince(slug, quarterStart);

  const joined = members.data
    ? thisMonth(joinedSince(members.data.content, monthStart), "joined")
    : {};

  const { delta: libraryDelta, detail: libraryDetail } = libraryVitalAnnotation(
    library,
    libraryThisMonth,
  );

  const last = lastSessionVital(lastSession, now);
  const backlogCount = countOf(backlog);

  let quarterValue: VitalValue = null;
  if (!heldThisQuarter.isPending) {
    quarterValue = heldThisQuarter.isError
      ? NO_VALUE
      : (heldThisQuarter.data ?? NO_VALUE);
  }

  return (
    <SectionCard title="Pulse">
      <div className="grid grid-cols-2 gap-x-8 gap-y-8 pt-3 md:grid-cols-3 lg:grid-cols-5">
        <Vital
          to={`${base}/backlog`}
          label={`${nounFor(backlogCount, "idea")} waiting`}
          value={backlogCount}
          detail={
            backlog.isError ? UNAVAILABLE : "asked for and not planned yet"
          }
        />
        <Vital
          to={`${base}/library`}
          label="in the Library"
          value={countOf(library)}
          delta={libraryDelta}
          detail={libraryDetail}
        />
        <Vital
          to={`${base}/people`}
          label={nounFor(memberCount, "member")}
          value={memberCount}
          delta={joined.delta}
          detail={joined.detail}
        />
        <Vital
          to={`${base}/schedule`}
          label={
            last.label ?? `${nounFor(last.value, "presenter")} last session`
          }
          value={last.value}
          detail={last.detail}
        />
        <Vital
          to={`${base}/schedule`}
          label={`${nounFor(quarterValue, "session")} this quarter`}
          value={quarterValue}
          detail={
            heldThisQuarter.isError
              ? UNAVAILABLE
              : "held since the quarter began"
          }
        />
      </div>
    </SectionCard>
  );
}

interface SessionQuery {
  isPending: boolean;
  isError: boolean;
  data: Session | null | undefined;
}

/** Derives the "presenters last session" vital value + detail from the last-session read. */
function lastSessionVital(
  query: SessionQuery,
  now: Date,
): { value?: VitalValue; label?: string; detail?: string } {
  if (query.isPending) {
    return { value: null };
  }
  if (query.isError) {
    return { value: NO_VALUE, detail: UNAVAILABLE };
  }
  if (!query.data) {
    return { label: "No sessions held yet" };
  }
  const session = query.data;
  return {
    value: distinctPresenters(session).length,
    detail: `${plural(slotCount(session), "talk")}, ${relativeTime(session.scheduledAt, now)}`,
  };
}
