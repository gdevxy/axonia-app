import type { ReactNode } from "react";

import { PageHeader } from "@/components/patterns/PageHeader";
import { SearchField } from "@/components/ui/SearchField";
import { SegmentedControl } from "@/components/ui/SegmentedControl";

export type Picture = "ball" | "flat" | "time";

const TELLS: Record<Picture, string> = {
  ball: "Tags known by the same people lie close together.",
  flat: "Tags known by the same people lie close together.",
  time: "What was held and shared, from the first day to the last.",
};

const PICTURES = [
  { id: "ball", label: "Ball" },
  { id: "flat", label: "Flat" },
  { id: "time", label: "Over time" },
];

/** What the map is, and what picks things out of it. */
export function MapLead({
  picture,
  onPicture,
  term,
  onTerm,
  found,
  children,
}: Readonly<{
  picture: Picture;
  onPicture: (next: Picture) => void;
  term: string;
  onTerm: (next: string) => void;
  /** What the search found, in words, or null while the box is empty. */
  found: string | null;
  children?: ReactNode;
}>) {
  return (
    <div className="flex flex-col gap-5">
      <PageHeader title="Map" description={TELLS[picture]} />
      <div className="flex flex-col gap-4 sm:flex-row sm:items-start xl:flex-col">
        <SegmentedControl
          label="Picture"
          hideLabel
          value={picture}
          options={PICTURES}
          onChange={(next) => onPicture(next as Picture)}
        />
        <div className="flex w-full flex-col gap-1.5 sm:w-64">
          <SearchField
            label="Find on the map"
            value={term}
            onChange={onTerm}
            placeholder="Tag, title or person"
          />
          <p
            role="status"
            className="text-muted-foreground min-h-lh pl-5 text-sm xl:empty:hidden"
          >
            {found}
          </p>
        </div>
      </div>
      {children}
    </div>
  );
}
