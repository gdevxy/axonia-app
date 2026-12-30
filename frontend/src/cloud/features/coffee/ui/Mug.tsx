/** A steaming mug wearing the axonia mark. The steam rises only where motion is welcome. */
export function Mug({ className }: Readonly<{ className?: string }>) {
  return (
    <svg
      viewBox="0 0 112 112"
      aria-hidden
      fill="none"
      strokeWidth="4"
      strokeLinecap="round"
      strokeLinejoin="round"
      className={className}
    >
      <g className="coffee-steam stroke-muted-foreground" strokeWidth="3.5">
        <path d="M36 34c-6-7 6-11 0-20" />
        <path d="M52 34c-6-8 6-14 0-26" />
        <path d="M68 34c-6-7 6-11 0-20" />
      </g>
      <g className="stroke-foreground">
        <path d="M84 54h6a13 13 0 0 1 0 26h-7" />
        <path
          d="M20 44h64v36a18 18 0 0 1-18 18H38a18 18 0 0 1-18-18z"
          className="fill-surface"
        />
      </g>
      <g className="stroke-primary" strokeWidth="3.5">
        <path d="M42 84 52 57l10 27" />
        <path d="M46 74.5l12.6 .8" strokeWidth="2.5" />
        <circle cx="58.8" cy="75.4" r="1.6" className="fill-primary" />
      </g>
      <path d="M10 106h84" className="stroke-border-strong" />
    </svg>
  );
}
