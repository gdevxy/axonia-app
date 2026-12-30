import type { ReactNode } from "react";

import type {
  ConnectionSection,
  SectionId,
} from "@/cloud/features/sso/domain/connection-sections";
import { Tabs } from "@/components/ui/Tabs";

interface ConnectionSectionNavProps {
  sections: readonly ConnectionSection[];
  selected: SectionId;
  onSelect: (id: SectionId) => void;
  /** Drawn at the far end of the tab row: one fact about the whole connection, not a section. */
  aside?: ReactNode;
  children: ReactNode;
}

/**
 * What replaces the step rail once the connection is live.
 *
 * A rail carries an order and a position because a walk has both. A summary has neither: every
 * section is finished, none unlocks another, and the one an administrator came back for is
 * whichever they came back for. So this names the sections and marks the open one, and nothing
 * here says anything about progress.
 *
 * {@link Tabs} rather than the row of pills this drew itself. The pills were the same shape as
 * the status chips the rest of the page is covered in, so the one row that could actually be
 * pressed looked like the rows that cannot, and carried no pointer cursor to say otherwise. Tabs
 * also state the relationship the pills only implied: these switch the panel below them, and the
 * roles now say so rather than leaving it to the layout.
 */
export function ConnectionSectionNav({
  sections,
  selected,
  onSelect,
  aside,
  children,
}: Readonly<ConnectionSectionNavProps>) {
  return (
    <Tabs
      label="Connection sections"
      items={sections}
      selected={selected}
      // The tab hands back a string; the id it names is one this page just supplied, so the
      // section carrying it is the authority on the narrowed type rather than a cast.
      onSelect={(id) => {
        const section = sections.find((candidate) => candidate.id === id);
        if (section !== undefined) {
          onSelect(section.id);
        }
      }}
      aside={aside}
    >
      {children}
    </Tabs>
  );
}
