import { Pencil, Trash2 } from "lucide-react";

import { Button } from "@/components/ui/Button";

interface Props {
  canManageSlot: boolean;
  removePending: boolean;
  onEdit: () => void;
  onRemove: () => void;
}

/** The two quiet controls at the end of a talk's title. Presenter membership (join, invite,
 *  withdraw, remove) lives on the avatar stack, not here. */
export function SlotActions({
  canManageSlot,
  removePending,
  onEdit,
  onRemove,
}: Readonly<Props>) {
  if (!canManageSlot) {
    return null;
  }
  return (
    <span className="flex shrink-0 items-center opacity-60 transition-opacity group-focus-within:opacity-100 group-hover:opacity-100 motion-reduce:transition-none [@media(hover:none)]:opacity-100">
      <Button
        variant="ghost"
        size="sm"
        aria-label="Edit talk"
        className="text-muted-foreground hover:text-primary-ink size-11 p-0 md:size-9"
        onPress={onEdit}
      >
        <Pencil className="size-4" />
      </Button>
      <Button
        variant="ghost"
        size="sm"
        aria-label="Remove talk"
        className="text-muted-foreground hover:text-danger-ink size-11 p-0 md:size-9"
        isDisabled={removePending}
        onPress={onRemove}
      >
        <Trash2 className="size-4" />
      </Button>
    </span>
  );
}
