import { type RefObject, useEffect } from "react";

import type { Projection } from "@/components/nerve/camera";
import { labelColumn, measureLabels } from "@/components/nerve/label-column";
import type { Weave } from "@/components/nerve/nerve-data";
import {
  type NamesMode,
  useNamesMode,
} from "@/components/nerve/use-names-mode";
import { useNerveStore } from "@/components/nerve/use-nerve";
import {
  areFannedOut,
  nameTops,
} from "@/features/expertise/ui/subjects/name-places";

function place(
  list: HTMLElement,
  projection: Projection,
  weave: Weave,
): boolean {
  const names = [...list.children] as HTMLElement[];
  const column = labelColumn(projection, weave, names.length);
  const tops = nameTops(
    projection.viewport,
    column.ends,
    measureLabels(list, column),
  );
  const { left, top } = list.getBoundingClientRect();
  const scrolled = list.closest("main")?.scrollTop ?? 0;
  names.forEach((name, index) => {
    const y = (tops[index] ?? 0) - top - scrolled;
    const next = `translate(${(column.x - left).toFixed(1)}px, ${y.toFixed(1)}px)`;
    if (name.style.transform !== next) name.style.transform = next;
  });
  return areFannedOut(projection);
}

/** Keeps the children of a list on the strands they name, for as long as the nerve is drawn. */
export function useNamePlaces(
  listRef: RefObject<HTMLElement | null>,
  count: number,
): NamesMode {
  const store = useNerveStore();
  const { mode, onPlaced } = useNamesMode();
  const drawn = mode !== "list";
  useEffect(() => {
    if (!drawn) return undefined;
    const list = listRef.current;
    if (list === null) return undefined;
    const release = store.onFrame((projection, weave) => {
      if (place(list, projection, weave)) onPlaced();
    });
    return () => {
      release();
      for (const name of list.children) {
        (name as HTMLElement).style.transform = "";
      }
    };
  }, [store, listRef, drawn, count, onPlaced]);
  return mode;
}
