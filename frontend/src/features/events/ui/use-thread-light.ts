import { useEffect, useRef } from "react";

import { drawnColumn } from "@/components/nerve/nerve-data";
import { useNerveStore } from "@/components/nerve/use-nerve";
import {
  type TalkStrand,
  useTalkStrands,
} from "@/features/events/api/use-talk-strands";
import type { Session } from "@/features/events/domain/session";
import { isOpen } from "@/features/events/domain/slot";
import { talksOf } from "@/features/events/domain/talk-strands";
import { useStrands } from "@/features/strands/api/use-strands";

/** How many sessions back the light starts, so it is seen coming. */
const RUN_UP = 8;

interface Given {
  readonly session: Session;
  /** The strand of each talk somebody gives; null for one that runs on none yet. */
  readonly strands: ReadonlyMap<number, number | null>;
}

function givenTalks(
  session: Session,
  strands: ReadonlyMap<number, TalkStrand>,
): Given {
  return {
    session,
    strands: new Map(
      talksOf(session)
        .filter(({ slot }) => !isOpen(slot))
        .map(({ slot }) => [slot.id, strands.get(slot.id)?.index ?? null]),
    ),
  };
}

/** The strand of a talk that was just given, else of one just named; undefined when nothing was
 *  added. A new talk comes first, since it can settle the strand of an older one beside it. A
 *  strand that only became known while the session stayed the same is no news. */
function addedStrand(before: Given, after: Given): number | null | undefined {
  if (before.session === after.session) return undefined;
  if (before.session.id !== after.session.id) return undefined;
  const talks = [...after.strands];
  const given = talks.find(([slotId]) => !before.strands.has(slotId));
  if (given !== undefined) return given[1];
  return talks.find(
    ([slotId, strand]) =>
      strand !== null && before.strands.get(slotId) === null,
  )?.[1];
}

/**
 * Lights the nerve up when a talk joins the session on show: a light runs along the talk's strand
 * to the session, or the session flashes where it stands. Answers which strand each talk runs on.
 */
export function useThreadLight(
  slug: string,
  session: Session | null,
  way: "travel" | "flash",
): ReadonlyMap<number, TalkStrand> {
  const nerve = useNerveStore();
  const sessions = useStrands(slug).data?.sessions;
  const strands = useTalkStrands(slug, session);
  const before = useRef<Given | null>(null);

  useEffect(() => {
    if (session === null || sessions === undefined) return;
    const after = givenTalks(session, strands);
    const added =
      before.current === null ? undefined : addedStrand(before.current, after);
    before.current = after;
    const place = sessions.findIndex(({ id }) => id === session.id);
    if (added === undefined || place === -1) return;
    const column = drawnColumn(sessions.length, place);
    if (added === null || way === "flash") {
      nerve.flash(column, added);
      return;
    }
    nerve.travel({
      strand: added,
      fromColumn: Math.max(0, column - RUN_UP),
      toColumn: column,
      onArrival: () => nerve.flash(column, added),
    });
  }, [nerve, session, sessions, strands, way]);

  return strands;
}
