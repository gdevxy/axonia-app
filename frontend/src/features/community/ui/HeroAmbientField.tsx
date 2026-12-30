import { type ComponentType, lazy, Suspense, useMemo } from "react";

import type { AmbientFieldProps } from "@/components/patterns/ambient-field/AmbientField";
import type { Light } from "@/components/patterns/ambient-field/mote-field";
import type { Seam } from "@/components/patterns/ambient-field/paint-motes";
import {
  type Community,
  isArchived,
} from "@/features/community/domain/community";
import { communityHue } from "@/features/community/ui/community-accent";
import { useActivityTrace } from "@/features/health/api/use-activity-trace";
import {
  type Act,
  visibleActsOf,
} from "@/features/health/domain/activity-trace";
import { seedOf } from "@/lib/seeded-random";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

const NO_FIELD: ComponentType<AmbientFieldProps> = () => null;

const AmbientField = lazy(() =>
  import("@/components/patterns/ambient-field/AmbientField").then(
    (module) => ({ default: module.AmbientField }),
    () => ({ default: NO_FIELD }),
  ),
);

const SIZE = { session: "large", addition: "medium", join: "small" } as const;

export function toLight(act: Act, days: number): Light {
  return {
    key: `${act.kind}:${act.daysAgo}:${act.ordinal}`,
    position: 1 - (act.daysAgo + 0.5) / days,
    freshness: 1 - act.daysAgo / days,
    size: SIZE[act.kind],
    blooms: act.kind === "addition",
  };
}

/** How much of a picture beside the words has thinned out towards them. */
const THINNED = 0.4;

/** Where the ink may change: under a picture above the words, or inside one beside them. */
export function seamOf(host: HTMLElement): Seam {
  const banner = host.querySelector<HTMLElement>(
    '[data-ceremony-part="banner"]',
  );
  const left = banner?.offsetLeft ?? 0;
  return left > 0
    ? { at: left + (banner?.offsetWidth ?? 0) * THINNED, upright: true }
    : { at: banner?.offsetHeight ?? 0, upright: false };
}

export function HeroAmbientField({
  community,
}: Readonly<{ community: Community }>) {
  const archived = isArchived(community);
  const { data } = useActivityTrace(community.slug, { enabled: !archived });
  const dark = useIsDarkTheme();
  const photo = community.heroUrl != null;
  const inks = useMemo<AmbientFieldProps["inks"]>(
    () => ({
      upper: photo || dark ? "light" : "accent",
      lower: dark ? "light" : "accent",
    }),
    [photo, dark],
  );
  const lights = useMemo(
    () =>
      data ? visibleActsOf(data).map((act) => toLight(act, data.days)) : [],
    [data],
  );
  if (!data || archived) {
    return null;
  }
  return (
    <Suspense fallback={null}>
      <AmbientField
        lights={lights}
        seed={seedOf(community.slug)}
        hue={communityHue(community)}
        inks={inks}
        seam={seamOf}
      />
    </Suspense>
  );
}
