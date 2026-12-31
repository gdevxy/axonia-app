import type { Reading } from "@/features/expertise/ui/expertise-readings";

/** What a reading measured, and every tag it lists with the value it ordered them by. */
export function ReadingDetails({
  title,
  reading,
  onChoose,
}: Readonly<{
  title: string;
  reading: Reading;
  onChoose: (tag: string) => void;
}>) {
  return (
    <>
      <div className="flex flex-col gap-1.5">
        <h2 className="font-display pr-10 text-2xl font-semibold">{title}</h2>
        <p className="text-muted-foreground text-base">{reading.statement}</p>
      </div>
      {reading.rows.length > 0 && (
        <ul className="divide-border flex flex-col divide-y">
          {reading.rows.map(({ tag, value }) => (
            <li key={tag}>
              <button
                type="button"
                onClick={() => onChoose(tag)}
                className="group focus-visible:ring-focus-ring flex min-h-14 w-full cursor-pointer flex-col justify-center rounded-lg py-2 text-left outline-none focus-visible:ring-2"
              >
                <span className="text-base font-medium break-words group-hover:underline">
                  {tag}
                </span>
                <span className="text-muted-foreground text-sm">{value}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {reading.kind === "rank" && reading.rows.length < reading.total && (
        <p className="text-muted-foreground text-sm">
          The first {reading.rows.length} of {reading.total}
        </p>
      )}
    </>
  );
}
