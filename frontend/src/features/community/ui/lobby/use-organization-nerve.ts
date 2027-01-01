import { useMemo, useState } from "react";

import type { Room } from "@/components/nerve/camera";
import { UNBORN } from "@/components/nerve/nerve-data";
import { useNerve } from "@/components/nerve/use-nerve";
import { useOrganizationNerveData } from "@/features/strands/api/use-organization-nerve";
import type { WovenStrand } from "@/features/strands/domain/rhythm";
import { useMediaQuery } from "@/lib/use-media-query";

/** How many names always fit between the title and the first cards. On a phone each is a full
 *  touch target. */
const MOST = { phone: 4, low: 6, usual: 11 };

function useMostNames(): number | undefined {
  const phone = useMediaQuery("(max-width: 767px)");
  const low = useMediaQuery("(max-height: 799px)");
  const usual = useMediaQuery("(max-height: 959px)");
  if (phone) return MOST.phone;
  if (low) return MOST.low;
  return usual ? MOST.usual : undefined;
}

export interface OrganizationNerve {
  /** One per community that has met; empty before the first session anywhere, undefined until known. */
  readonly strands: readonly WovenStrand[] | undefined;
  /** The picture is the ring of before the first session. */
  readonly isRing: boolean;
  readonly pointAt: (strand: number | null) => void;
  /** Where the picture may spread, null until the page has measured it. */
  readonly room: Room | null;
  readonly makeRoom: (room: Room | null) => void;
}

/** Shows the whole organization behind the page: a strand per community, or the ring before any met. */
export function useOrganizationNerve(shown: boolean): OrganizationNerve {
  const { strands, nerve } = useOrganizationNerveData(useMostNames());
  const [room, makeRoom] = useState<Room | null>(null);
  const [highlight, pointAt] = useState<number | null>(null);
  const isRing = shown && nerve === UNBORN;
  useNerve(
    useMemo(() => {
      if (!shown || nerve === null) return null;
      const view = { kind: isRing ? ("ring" as const) : ("whole" as const) };
      return {
        data: nerve,
        view: room === null ? view : { ...view, room },
        highlight: isRing ? null : highlight,
      };
    }, [shown, nerve, isRing, highlight, room]),
  );
  return { strands, isRing, pointAt, room, makeRoom };
}
