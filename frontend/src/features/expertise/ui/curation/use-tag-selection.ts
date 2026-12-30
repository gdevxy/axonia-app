import { useState } from "react";

export interface TagSelection {
  readonly selected: ReadonlySet<string>;
  readonly toggle: (tag: string) => void;
  readonly clear: () => void;
}

/** The tags picked on the board, for one action to take them all. */
export function useTagSelection(): TagSelection {
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  return {
    selected,
    toggle: (tag) =>
      setSelected((before) => {
        const next = new Set(before);
        if (!next.delete(tag)) next.add(tag);
        return next;
      }),
    clear: () => setSelected(new Set()),
  };
}
