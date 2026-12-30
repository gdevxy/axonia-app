import { useSyncExternalStore } from "react";

import type { NerveStore } from "@/components/nerve/nerve-store";

const FIBRES = [-4, -3, -2, -1, 0, 1, 2, 3, 4];

/** One fibre: bundled with the others at the left, on its own at the right. */
const fibre = (place: number) =>
  `M0 ${String(58 - place * 3)}C34 ${String(58 - place * 3)} 46 ${String(46 + place * 4)} 100 ${String(44 + place * 12)}`;

/** The ground a page stands on where no picture can be drawn: the accent's light and a few still
 *  fibres. The calm band of a guild's other pages is the light alone. */
export function StillNerve({ store }: Readonly<{ store: NerveStore }>) {
  const scene = useSyncExternalStore(store.subscribe, store.scene, () => null);
  if (scene === null) return null;
  return (
    <div
      aria-hidden
      data-testid="still-nerve"
      className="absolute inset-0 bg-[radial-gradient(110%_56%_at_100%_16%,color-mix(in_srgb,var(--primary)_13%,transparent),transparent)]"
    >
      {scene.view.kind !== "hint" && (
        <svg
          viewBox="0 0 100 100"
          preserveAspectRatio="none"
          className="stroke-primary absolute top-0 right-0 h-[46dvh] w-3/4 mask-b-from-60% mask-l-from-20% fill-none opacity-35 lg:h-[80dvh] lg:w-3/5"
        >
          {FIBRES.map((place) => (
            <path
              key={place}
              d={fibre(place)}
              vectorEffect="non-scaling-stroke"
              strokeWidth={1.5}
            />
          ))}
        </svg>
      )}
    </div>
  );
}
