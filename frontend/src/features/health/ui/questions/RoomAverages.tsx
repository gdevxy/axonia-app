import { AverageBars } from "@/components/patterns/average-bars/AverageBars";
import { formatAverage } from "@/components/patterns/average-bars/format-average";
import type { HealthSnapshot } from "@/features/health/domain/health";
import { EvidenceTitle } from "@/features/health/ui/questions/Facts";
import { plural } from "@/lib/plural";

type Learning = HealthSnapshot["learning"];

/** Compared at the one decimal shown, so 8.26 against 8.3 never reads as a fall. */
function changeText(current: number, previous: number | null): string | null {
  if (previous === null) return null;
  const now = Math.round(current * 10);
  const before = Math.round(previous * 10);
  if (now > before) return `up from ${formatAverage(previous)}`;
  if (now < before) return `down from ${formatAverage(previous)}`;
  return "same as before";
}

function AverageRow({
  label,
  average,
  previous,
}: Readonly<{
  label: string;
  average: number | null;
  previous: number | null;
}>) {
  if (average === null) return null;
  const change = changeText(average, previous);
  return (
    <li className="min-w-0">
      <AverageBars value={average} label={label} />
      <p className="mt-3 flex flex-wrap items-baseline gap-x-2">
        <span
          aria-hidden="true"
          className="font-display text-foreground text-[1.75rem] leading-none font-semibold tracking-[-0.03em]"
        >
          {formatAverage(average)}
        </span>{" "}
        {change !== null && (
          <span className="text-foreground/75 text-xs font-semibold">
            {change}
          </span>
        )}
      </p>{" "}
      <p className="text-muted-foreground mt-1.5 text-xs">{label}</p>
    </li>
  );
}

/** What attendees said of the sessions held in the window, counted only once each was revealed. */
export function RoomAverages({ learning }: Readonly<{ learning: Learning }>) {
  return (
    <div className="border-border mt-10 border-t pt-6">
      <EvidenceTitle>In the room</EvidenceTitle>
      {learning.sessions === 0 ? (
        <p className="text-muted-foreground mt-2">
          {learning.sessionsTooFew > 0
            ? "Too few answers to show"
            : "No feedback yet"}
        </p>
      ) : (
        <>
          <p className="text-muted-foreground mt-1 text-xs">
            {`${plural(learning.answers, "answer")} across ${plural(learning.sessions, "session")}`}
          </p>
          <ul className="mt-5 grid grid-cols-2 gap-x-8 gap-y-6">
            <AverageRow
              label="Learned"
              average={learning.learned}
              previous={learning.previousLearned}
            />
            <AverageRow
              label="Enjoyed"
              average={learning.enjoyed}
              previous={learning.previousEnjoyed}
            />
          </ul>
        </>
      )}
    </div>
  );
}
