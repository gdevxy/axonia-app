import { useMemo, useState } from "react";

import type {
  MapContributions,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import {
  areasMatching,
  type MapSearch,
  searchMap,
} from "@/features/expertise/ui/map-search";
import { useDebouncedValue } from "@/lib/use-debounced-value";

/** Long enough that a term is matched once rather than per keystroke: each settled term lights the whole picture anew. */
const SETTLES_MS = 180;

export interface TermSearch {
  readonly term: string;
  readonly setTerm: (next: string) => void;
  readonly clear: () => void;
  /** The term once typing paused; empty as soon as the box is. */
  readonly settled: string;
  readonly found: MapSearch | null;
  /** The tags it names itself, which it can answer about. */
  readonly matched: readonly string[];
  /** Every tag to light: those it names, and those the contributions it found stand on. Null when it found nothing. */
  readonly tags: ReadonlySet<string> | null;
}

export function useMapSearch(
  topics: TopicNode[],
  contributions: MapContributions | undefined,
): TermSearch {
  const [term, setTerm] = useState("");
  const paused = useDebouncedValue(term, SETTLES_MS);
  const settled = term.trim() === "" ? "" : paused;
  const found = useMemo(() => {
    const items = contributions?.items ?? [];
    const people = new Map(
      (contributions?.people ?? []).map((person) => [person.userId, person]),
    );
    return searchMap(settled, { topics, items, people });
  }, [settled, topics, contributions]);
  const matched = useMemo(
    () => areasMatching(settled, topics),
    [settled, topics],
  );
  const tags = useMemo(() => {
    if (found === null) return null;
    const lit = new Set(found.tags);
    for (const { signalId, canonicalTag } of contributions?.items ?? [])
      if (found.hits.has(signalId)) lit.add(canonicalTag);
    return lit.size === 0 ? null : lit;
  }, [found, contributions]);
  return {
    term,
    setTerm,
    clear: () => setTerm(""),
    settled,
    found,
    matched,
    tags,
  };
}
