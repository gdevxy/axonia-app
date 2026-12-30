import { cn } from "@/lib/cn";

const WIDTH = 1200;
const HEIGHT = 300;
const TRUNK = 170;
const SPREAD_GAP = 90;
const FIBRE_SHARE = 0.022;
const MOST_FIBRES = 14;

interface Ribbon {
  readonly share: number;
  readonly from: number;
  readonly to: number;
}

function ribbonsOf(shares: readonly number[]): Ribbon[] {
  const gap =
    shares.length > 1 ? Math.min(18, SPREAD_GAP / (shares.length - 1)) : 0;
  const tall = HEIGHT - gap * (shares.length - 1);
  const before = shares.map((_, index) =>
    shares.slice(0, index).reduce((sum, share) => sum + share, 0),
  );
  return shares.map((share, index) => ({
    share,
    from: (before[index] ?? 0) * tall + gap * index,
    to: (HEIGHT - TRUNK) / 2 + (before[index] ?? 0) * TRUNK,
  }));
}

const curve = (from: number, to: number) =>
  `C${WIDTH * 0.42},${from} ${WIDTH * 0.5},${to} ${WIDTH},${to}`;

function RibbonMark({
  ribbon,
  tall,
  strong,
}: Readonly<{ ribbon: Ribbon; tall: number; strong: boolean }>) {
  const { share, from, to } = ribbon;
  const starts = share * tall;
  const ends = share * TRUNK;
  const fibres = Math.min(
    MOST_FIBRES,
    Math.max(2, Math.round(share / FIBRE_SHARE)),
  );
  return (
    <g className={strong ? "text-data-1" : "text-control-edge"}>
      <path
        d={`M0,${from} ${curve(from, to)} L${WIDTH},${to + ends} C${WIDTH * 0.5},${to + ends} ${WIDTH * 0.42},${from + starts} 0,${from + starts} Z`}
        fill="currentColor"
        opacity={strong ? 0.24 : 0.12}
      />
      {Array.from({ length: fibres }, (_, fibre) => {
        const at = (fibre + 0.5) / fibres;
        const start = from + starts * at;
        return (
          <path
            key={fibre}
            d={`M0,${start} ${curve(start, to + ends * at)}`}
            fill="none"
            stroke="currentColor"
            strokeWidth={strong ? 1.6 : 1}
            opacity={strong ? 0.85 : 0.5}
            vectorEffect="non-scaling-stroke"
          />
        );
      })}
    </g>
  );
}

/**
 * Every talk of the window running from whoever gave it into one stage: one ribbon per speaker,
 * widest first, the first `strong` of them lit. No label, no title, no focus: position is the only
 * identity a ribbon has, which keeps the speakers anonymous by the way they are drawn.
 */
export function StageFan({
  shares,
  strong,
}: Readonly<{ shares: readonly number[]; strong: number }>) {
  const ribbons = ribbonsOf(shares);
  const gaps = ribbons.at(-1);
  const tall =
    gaps === undefined || shares.length === 1
      ? HEIGHT
      : (HEIGHT - gaps.from) / Math.max(gaps.share, Number.EPSILON);
  return (
    <div
      aria-hidden
      data-stage-fan
      className="relative mt-5 h-56 pr-12 md:h-72"
    >
      <div className="relative h-full">
        <svg
          viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
          preserveAspectRatio="none"
          className="absolute inset-0 size-full"
        >
          {ribbons.map((ribbon, index) => (
            <RibbonMark
              key={index}
              ribbon={ribbon}
              tall={tall}
              strong={index < strong}
            />
          ))}
        </svg>
        {ribbons.map((ribbon, index) => (
          <span
            key={index}
            data-speaker={index < strong ? "half" : "rest"}
            style={{
              top: `${(ribbon.from / HEIGHT) * 100}%`,
              height: `${((ribbon.share * tall) / HEIGHT) * 100}%`,
            }}
            className={cn(
              "absolute left-0 w-1.5 rounded-full",
              index < strong ? "bg-data-1" : "bg-control-edge",
            )}
          />
        ))}
        <span className="border-foreground text-foreground absolute top-1/2 -right-12 w-16 border-t pt-1 text-right text-xs font-semibold">
          half
        </span>
      </div>
    </div>
  );
}
