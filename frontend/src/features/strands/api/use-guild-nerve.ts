import { useMemo } from "react";

import type { NerveView } from "@/components/nerve/camera";
import { type NerveData, UNBORN } from "@/components/nerve/nerve-data";
import { useNerve, useNervePlace } from "@/components/nerve/use-nerve";
import { useStrands } from "@/features/strands/api/use-strands";
import { nerveOf } from "@/features/strands/domain/strands";

/** The guild's nerve: null while its strands are on their way, the ring's own while it has none. */
function useGuildNerveData(slug: string): NerveData | null {
  const { data, isError } = useStrands(slug);
  return useMemo(() => {
    if (data === undefined) return isError ? UNBORN : null;
    return nerveOf(data) ?? UNBORN;
  }, [data, isError]);
}

/** The calm band above every page of a guild. */
export function useGuildPlace(slug: string): void {
  const data = useGuildNerveData(slug);
  useNervePlace(
    useMemo(
      () =>
        data === null
          ? null
          : { data, view: { kind: "hint" as const }, highlight: null },
      [data],
    ),
  );
}

/** What one page shows of the guild's nerve. Pass a stable `view`; a guild that never met shows the ring. */
export function useGuildNerve(
  slug: string,
  view: NerveView,
  highlight: number | null = null,
): NerveData | null {
  const data = useGuildNerveData(slug);
  useNerve(
    useMemo(() => {
      if (data === null) return null;
      return data === UNBORN
        ? { data, view: { kind: "ring" as const }, highlight: null }
        : { data, view, highlight };
    }, [data, view, highlight]),
  );
  return data;
}
