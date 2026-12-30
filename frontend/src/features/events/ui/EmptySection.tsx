import { useSectionTypes } from "@/features/events/api/use-section-types";
import type { Section } from "@/features/events/domain/section";

/** What a section without a talk says: one that lives on talks still waits for them. */
export function EmptySection({
  section,
  shaping,
}: Readonly<{ section: Section; shaping: boolean }>) {
  const { data, isPending } = useSectionTypes();
  if (isPending) return <p className="text-base">&nbsp;</p>;
  const isOpenDiscussion =
    data !== undefined &&
    !data.find(({ id }) => id === section.sectionTypeId)?.expectsPresenter;
  if (isOpenDiscussion) {
    return <p className="text-muted-foreground text-base">Open discussion</p>;
  }
  return (
    <p className="text-muted-foreground text-base">
      {shaping ? "No talk yet" : "No talk was recorded"}
    </p>
  );
}
