import { GripVertical, X } from "lucide-react";
import type { ReactNode } from "react";

import { IconButton } from "@/components/ui/IconButton";

/** The head of one section in a structure being edited: only the grip carries the drag listeners,
 *  so the fields underneath stay fully interactive. */
export function SectionRowHead({
  index,
  handle,
  children,
  heldBy,
  onRemove,
}: Readonly<{
  index: number;
  handle: object;
  children?: ReactNode;
  /** Why the section cannot be removed yet, when it cannot. */
  heldBy?: string | undefined;
  onRemove: () => void;
}>) {
  return (
    <div className="flex items-center gap-2">
      <button
        type="button"
        aria-label={`Reorder section ${index + 1}`}
        className="text-muted-foreground focus-visible:ring-focus-ring -ml-2 grid min-h-11 w-8 cursor-grab touch-none place-items-center rounded-md outline-none select-none focus-visible:ring-2"
        {...handle}
      >
        <GripVertical aria-hidden size={16} />
      </button>
      <span className="text-foreground min-w-0 flex-1 text-base font-semibold">
        Section {index + 1}
        {children}
        {heldBy !== undefined && (
          <span className="text-muted-foreground block text-sm font-normal">
            {heldBy}
          </span>
        )}
      </span>
      <IconButton
        label={`Remove section ${index + 1}`}
        isDisabled={heldBy !== undefined}
        onPress={onRemove}
      >
        <X aria-hidden size={16} />
      </IconButton>
    </div>
  );
}
