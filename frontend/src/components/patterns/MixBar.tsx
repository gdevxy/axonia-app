interface MixPart {
  readonly key: string;
  /** The count and what it counts, such as "3 talks". */
  readonly label: string;
  readonly count: number;
  readonly dotClassName: string;
}

/** What a whole is made of: one bar, and every part named under it. Absent while there is nothing. */
export function MixBar({
  parts,
  aside,
}: Readonly<{ parts: readonly MixPart[]; aside?: string | undefined }>) {
  const present = parts.filter(({ count }) => count > 0);
  const total = present.reduce((sum, { count }) => sum + count, 0);
  if (total === 0) return null;
  return (
    <div>
      <div aria-hidden className="flex h-2.5 gap-0.5">
        {present.map(({ key, count, dotClassName }) => (
          <span
            key={key}
            className={`${dotClassName} min-w-2 rounded-xs first:rounded-l-full last:rounded-r-full`}
            style={{ flexGrow: count }}
          />
        ))}
      </div>
      <ul className="text-muted-foreground mt-3 flex flex-wrap items-center gap-x-5 gap-y-1 text-sm">
        {present.map(({ key, label, dotClassName }) => (
          <li key={key} className="inline-flex items-center gap-2">
            <span
              aria-hidden
              className={`size-2.5 rounded-full ${dotClassName}`}
            />
            {label}
          </li>
        ))}
        {aside !== undefined && <li>{aside}</li>}
      </ul>
    </div>
  );
}
