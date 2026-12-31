import { useParams, useSearchParams } from "react-router-dom";

import { EmptyState } from "@/components/patterns/EmptyState";
import { PageHeader } from "@/components/patterns/PageHeader";
import { useExpertiseMap } from "@/features/expertise/api/use-expertise-map";
import { ExpertiseMap } from "@/features/expertise/ui/map/ExpertiseMap";

export function ExpertiseMapView() {
  const { slug = "" } = useParams();
  const [, setParams] = useSearchParams();
  const { data, isLoading, isError } = useExpertiseMap(slug);

  function seeWhoKnows(tag: string) {
    setParams(
      (prev) => {
        const updated = new URLSearchParams(prev);
        updated.set("view", "search");
        updated.set("term", tag);
        return updated;
      },
      { replace: true },
    );
  }

  if (data !== undefined && data.topics.length > 0)
    return <ExpertiseMap slug={slug} map={data} onSeeWhoKnows={seeWhoKnows} />;
  return (
    <section className="flex flex-col gap-6">
      <PageHeader title="Map" />
      {isLoading && (
        <p className="text-muted-foreground text-sm">Loading the map…</p>
      )}
      {isError && (
        <p role="alert" className="text-danger-ink text-sm">
          Could not load the map.
        </p>
      )}
      {data?.topics.length === 0 && (
        <EmptyState
          title="Nothing shared yet"
          description="As members host sessions and share artifacts, the subjects this community knows show up here."
        />
      )}
    </section>
  );
}
