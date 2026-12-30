import { useSearchParams } from "react-router-dom";

import { useNerveAsleep } from "@/components/nerve/use-nerve";
import { PageHeader } from "@/components/patterns/PageHeader";
import { viewOf } from "@/features/expertise/domain/expertise-view";
import { ExpertiseMapView } from "@/features/expertise/ui/ExpertiseMapView";
import { ExpertiseSearchView } from "@/features/expertise/ui/ExpertiseSearchView";
import { SubjectsView } from "@/features/expertise/ui/subjects/SubjectsView";

/** The map draws with a renderer of its own, so the nerve sleeps while it shows. */
function MapPage() {
  useNerveAsleep();
  return (
    <section className="flex flex-col gap-6">
      <PageHeader title="Map" />
      <ExpertiseMapView />
    </section>
  );
}

/** Three views of what a community knows; the address alone decides which one shows. */
export function ExpertisePage() {
  const [params] = useSearchParams();
  const view = viewOf(params);
  if (view === "map") return <MapPage />;
  if (view === "search") return <ExpertiseSearchView />;
  return <SubjectsView />;
}
