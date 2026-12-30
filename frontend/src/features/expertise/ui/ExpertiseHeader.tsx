import type { ReactNode } from "react";

import { MixBar } from "@/components/patterns/MixBar";
import { OwnPageHeader } from "@/components/patterns/OwnPageHeader";
import { declaredOnly } from "@/features/expertise/domain/declared-areas";
import type { SelfView } from "@/features/expertise/domain/expertise";
import { summarize } from "@/features/expertise/ui/expertise-summary";
import { TIER_META, TIER_ORDER } from "@/features/expertise/ui/tier-meta";
import { useMe } from "@/features/identity/api/use-me";
import { ownIdentity } from "@/features/identity/domain/own-identity";
import { plural } from "@/lib/plural";

interface Props {
  /** Undefined when the view could not load: the header then names the member and claims
   *  nothing about their areas. */
  view: SelfView | undefined;
  /** Rendered in the top-right: the visibility control. */
  action?: ReactNode;
}

/** Every tier alike, from the view it is handed: the toolbar never narrows it; a community's page hands it that community's view. */
export function ExpertiseHeader({ view, action }: Readonly<Props>) {
  const me = useMe();
  const summary =
    view === undefined
      ? undefined
      : summarize(view.areas, declaredOnly(view).length);
  return (
    <OwnPageHeader
      title="My expertise"
      person={ownIdentity(me.data)}
      subject={me.data?.id ?? null}
      standing={summary?.standing}
      action={action}
    >
      {summary !== undefined && (
        <MixBar
          parts={TIER_ORDER.map((tier) => ({
            key: tier,
            label: `${summary.counts[tier]} ${TIER_META[tier].label}`,
            count: summary.counts[tier],
            dotClassName: TIER_META[tier].dotClassName,
          }))}
          aside={
            summary.totalSignals > 0
              ? `Seen in ${plural(summary.totalSignals, "contribution")}`
              : undefined
          }
        />
      )}
    </OwnPageHeader>
  );
}
