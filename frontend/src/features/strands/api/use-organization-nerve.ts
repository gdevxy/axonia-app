import { useMemo } from "react";

import { type NerveData, UNBORN } from "@/components/nerve/nerve-data";
import { MAX_STRANDS } from "@/components/nerve/shaders";
import { useNervePlace } from "@/components/nerve/use-nerve";
import { useOrganizationRhythm } from "@/features/strands/api/use-strands";
import {
  organizationNerve,
  type WovenStrand,
  wovenStrands,
} from "@/features/strands/domain/rhythm";
import { useNow } from "@/lib/use-wake-at";

/**
 * The organization's nerve, a strand per community that has met. The strands are undefined until
 * known; the picture is null on its way there, and the ring's own while nobody met or none loads.
 */
export function useOrganizationNerveData(most = MAX_STRANDS): {
  strands: readonly WovenStrand[] | undefined;
  nerve: NerveData | null;
} {
  const { data, isError } = useOrganizationRhythm();
  const now = useNow();
  const strands = useMemo(
    () => (data === undefined ? undefined : wovenStrands(data, most)),
    [data, most],
  );
  const nerve = useMemo(() => {
    if (strands === undefined) return isError ? UNBORN : null;
    return organizationNerve(strands, now) ?? UNBORN;
  }, [strands, isError, now]);
  return { strands, nerve };
}

/** The calm band above every page that belongs to the organization rather than to one guild. */
export function useOrganizationPlace(): void {
  const { nerve } = useOrganizationNerveData();
  useNervePlace(
    useMemo(
      () =>
        nerve === null
          ? null
          : { data: nerve, view: { kind: "hint" as const }, highlight: null },
      [nerve],
    ),
  );
}
