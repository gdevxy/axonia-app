import { PageHeader } from "@/components/patterns/PageHeader";
import { AnimatedCount } from "@/components/ui/AnimatedCount";
import { useLibraryStats } from "@/features/knowledge/api/use-library-insights";
import type { LibraryStats } from "@/features/knowledge/domain/library-stats";
import { pluralWord } from "@/lib/plural";

function VitalityLine({
  stats,
}: Readonly<{ stats: LibraryStats | undefined }>) {
  if (!stats) {
    return (
      <p className="text-muted-foreground text-lg">Counting what is here…</p>
    );
  }
  if (stats.total === 0) {
    return (
      <p className="text-muted-foreground text-lg">Nothing captured yet.</p>
    );
  }
  const count = "text-foreground font-semibold";
  return (
    <p className="text-muted-foreground text-lg">
      <AnimatedCount value={stats.total} className={count} />{" "}
      {pluralWord(stats.total, "artifact")}
      {stats.sessionCount > 0 && (
        <>
          {" "}
          from <AnimatedCount
            value={stats.sessionCount}
            className={count}
          />{" "}
          {pluralWord(stats.sessionCount, "session")}
        </>
      )}
      {stats.capturedThisMonth > 0 && (
        <>
          , <AnimatedCount value={stats.capturedThisMonth} className={count} />{" "}
          this month
        </>
      )}
    </p>
  );
}

export function LibraryHeader({ slug }: Readonly<{ slug: string }>) {
  const stats = useLibraryStats(slug);

  return (
    <header className="flex flex-col gap-3">
      <PageHeader title="Library" />
      <VitalityLine stats={stats.data} />
    </header>
  );
}
