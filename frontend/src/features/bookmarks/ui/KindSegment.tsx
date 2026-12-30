import { SegmentedControl } from "@/components/ui/SegmentedControl";
import type { SavedKind } from "@/features/bookmarks/domain/saved-filter";

const KIND_OPTIONS: ReadonlyArray<{ id: SavedKind; label: string }> = [
  { id: "all", label: "All" },
  { id: "artifact", label: "Artifacts" },
  { id: "session", label: "Sessions" },
];

/** Which kind of saved thing the list shows. */
export function KindSegment({
  value,
  onChange,
}: Readonly<{ value: SavedKind; onChange: (kind: SavedKind) => void }>) {
  return (
    <SegmentedControl
      label="Filter by kind"
      hideLabel
      value={value}
      options={KIND_OPTIONS}
      onChange={(kind) => onChange(kind as SavedKind)}
    />
  );
}
