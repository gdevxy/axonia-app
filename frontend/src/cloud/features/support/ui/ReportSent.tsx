import { Check } from "lucide-react";

import { Button } from "@/components/ui/Button";
import { CopyField } from "@/components/ui/CopyField";
import { DialogFooter } from "@/components/ui/DialogFooter";

/**
 * The reference is the only thing a reporter takes away, so it gets the whole screen rather than a line in a toast.
 * It joins their side of the conversation to the issue it became, which is what makes a later mail answerable.
 */
export function ReportSent({
  reference,
  onDone,
}: Readonly<{ reference: string; onDone: () => void }>) {
  return (
    <>
      <div className="flex items-center gap-3">
        <span className="bg-success/16 text-success-ink grid size-9 shrink-0 place-items-center rounded-full">
          <Check aria-hidden className="size-5" />
        </span>
        <p className="text-muted-foreground text-xs">
          Received. There is no need to email as well.
        </p>
      </div>
      <CopyField
        label="Reference"
        value={reference}
        copyLabel="Copy reference"
      />
      <DialogFooter>
        <Button onPress={onDone}>Done</Button>
      </DialogFooter>
    </>
  );
}
