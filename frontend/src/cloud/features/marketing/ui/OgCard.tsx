import { Logo } from "@/components/ui/Logo";

/**
 * The words of the 1200x630 social share card. `scripts/og-card.mjs` lays them over the front door's
 * own ring and writes public/og-card.png, which is what every unfurler actually fetches.
 */
export function OgCard() {
  return (
    <div
      className="text-foreground relative flex flex-col justify-between bg-[linear-gradient(90deg,var(--background)_0,color-mix(in_srgb,var(--background)_76%,transparent)_34%,transparent_62%)] p-16"
      style={{ width: 1200, height: 630 }}
    >
      <div className="flex items-center gap-4">
        <Logo size={56} />
        <span className="font-display text-4xl font-bold tracking-[-0.02em]">
          axonia
        </span>
      </div>
      <div>
        <p className="font-display max-w-[32rem] text-[5.25rem] leading-none font-semibold tracking-[-0.045em] text-balance">
          What a guild learns stays alive
        </p>
        <p className="text-muted-foreground mt-7 max-w-[24ch] text-3xl leading-snug">
          The home of a software engineering Community of Practice. Free.
        </p>
      </div>
    </div>
  );
}
