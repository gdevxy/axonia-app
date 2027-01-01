import { useDeferredValue } from "react";

/** A polite live region, filled one pass after it mounts so a screen reader hears it; a new `key` announces the same words again. */
export function Announcement({ text }: Readonly<{ text: string }>) {
  const shown = useDeferredValue(text, "");
  return (
    <p role="status" className="sr-only">
      {shown}
    </p>
  );
}
