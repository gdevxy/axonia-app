import { Check, Plus } from "lucide-react";

import { cn } from "@/lib/cn";

/** Puts an area on the member's list and takes it off again with the same press. */
export function LearnToggle({
  tag,
  isMine,
  isBusy,
  isFull,
  onToggle,
}: Readonly<{
  tag: string;
  isMine: boolean;
  isBusy: boolean;
  /** The list holds as many areas as it may, so only taking one off is left. */
  isFull: boolean;
  onToggle: () => void;
}>) {
  const Icon = isMine ? Check : Plus;
  return (
    <button
      type="button"
      onClick={onToggle}
      disabled={isBusy || (isFull && !isMine)}
      aria-label={
        isMine ? `On my list: ${tag}, take it off` : `Learn it: ${tag}`
      }
      className={cn(
        "focus-visible:ring-focus-ring focus-visible:ring-offset-background inline-flex min-h-11 shrink-0 cursor-pointer items-center justify-center gap-1.5 rounded-full border px-5 text-sm font-semibold whitespace-nowrap transition-colors outline-none focus-visible:ring-2 focus-visible:ring-offset-2 active:scale-[.98] disabled:cursor-default disabled:opacity-50",
        isMine
          ? "bg-strand-ink text-background border-transparent"
          : "border-strand/60 text-strand-ink enabled:hover:bg-strand/15",
      )}
    >
      <Icon size={16} aria-hidden />
      {isMine ? "On my list" : "Learn it"}
    </button>
  );
}
