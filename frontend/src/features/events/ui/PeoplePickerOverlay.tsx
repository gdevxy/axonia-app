import { type ReactNode, useState } from "react";
import {
  Dialog as AriaDialog,
  DialogTrigger,
  Popover,
  type PopoverProps,
} from "react-aria-components";

import {
  PeoplePickerPanel,
  type PeoplePickerPanelProps,
} from "@/features/events/ui/PeoplePickerPopover";

const MAX_HEIGHT = 360;

/**
 * The people picker laid over the page rather than inside it: no form takes its Enter, no box
 * that scrolls cuts it off, and Escape closes it alone.
 */
export function PeoplePickerOverlay({
  label,
  trigger,
  placement,
  ...panel
}: Readonly<
  {
    /** The picker's accessible name, such as "Add people". */
    label: string;
    /** The button that opens it. */
    trigger: ReactNode;
    placement: NonNullable<PopoverProps["placement"]>;
  } & Omit<PeoplePickerPanelProps, "onClose" | "focusSearchOnOpen">
>) {
  const [isOpen, setOpen] = useState(false);
  return (
    <DialogTrigger isOpen={isOpen} onOpenChange={setOpen}>
      {trigger}
      <Popover
        placement={placement}
        maxHeight={MAX_HEIGHT}
        className="border-border-strong bg-surface relative w-72 max-w-[calc(100vw-1.5rem)] overflow-y-auto overscroll-contain rounded-md border p-3 shadow-lg outline-none"
      >
        <AriaDialog aria-label={label} className="outline-none">
          <PeoplePickerPanel
            {...panel}
            onClose={() => setOpen(false)}
            focusSearchOnOpen
          />
        </AriaDialog>
      </Popover>
    </DialogTrigger>
  );
}
