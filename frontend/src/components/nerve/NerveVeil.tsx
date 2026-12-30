import { cn } from "@/lib/cn";

type VeilSide = "beside" | "under" | "above" | "below";

const LOOK: Record<VeilSide, string> = {
  beside:
    "bg-[linear-gradient(0deg,var(--background)_0,color-mix(in_srgb,var(--background)_88%,transparent)_42%,transparent_64%)] md:bg-[linear-gradient(90deg,var(--background)_0,color-mix(in_srgb,var(--background)_76%,transparent)_30%,transparent_58%)]",
  under:
    "bg-[linear-gradient(0deg,var(--background)_0,color-mix(in_srgb,var(--background)_88%,transparent)_42%,transparent_64%)] lg:bg-[linear-gradient(90deg,var(--background)_0,color-mix(in_srgb,var(--background)_76%,transparent)_34%,transparent_64%)]",
  above:
    "bg-[linear-gradient(180deg,var(--background)_0,color-mix(in_srgb,var(--background)_85%,transparent)_30%,transparent_54%)]",
  below:
    "bg-[linear-gradient(180deg,transparent_46%,color-mix(in_srgb,var(--background)_88%,transparent)_57%,var(--background)_66%)]",
};

/** Dims the picture where words stand, so that none of them lies on moving light. */
export function NerveVeil({
  side,
  shown = true,
}: Readonly<{ side: VeilSide; shown?: boolean }>) {
  return (
    <div
      aria-hidden
      className={cn(
        "pointer-events-none fixed inset-0 -z-10 transition-opacity duration-700",
        LOOK[side],
        shown ? "opacity-100" : "opacity-0",
      )}
    />
  );
}
