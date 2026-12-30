import { ChevronDown } from "lucide-react";
import { useRef, useState } from "react";

import { cn } from "@/lib/cn";
import { useClampedOverflow } from "@/lib/use-clamped-overflow";

/** Words cut to a few lines until their reader asks for the rest. Key it by its text: one edited
 *  longer fills the same lines, which no resize tells. */
export function ClampedText({
  text,
  className,
  folded = false,
}: Readonly<{
  text: string;
  /** The words' own look, with the `line-clamp-*` they are cut to. */
  className: string;
  /** Holds the words cut, whatever their reader asked for. */
  folded?: boolean;
}>) {
  const [asked, setAsked] = useState(false);
  const isExpanded = asked && !folded;
  const words = useRef<HTMLParagraphElement>(null);
  const cutOff = useClampedOverflow(words, !isExpanded);
  return (
    <>
      <p ref={words} className={cn(className, isExpanded && "line-clamp-none")}>
        {text}
      </p>
      {cutOff && (
        <button
          type="button"
          aria-expanded={isExpanded}
          onClick={() => setAsked(!isExpanded)}
          className="text-foreground focus-visible:ring-focus-ring flex min-h-11 cursor-pointer items-center gap-1 rounded-sm text-sm font-medium outline-none focus-visible:ring-2"
        >
          {isExpanded ? "Show less" : "Show more"}
          <ChevronDown
            aria-hidden
            className={cn(
              "size-4 transition-transform",
              isExpanded && "rotate-180",
            )}
          />
        </button>
      )}
    </>
  );
}
