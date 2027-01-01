import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextInput } from "@/components/ui/TextInput";

import { useDeleteCompany } from "../api/use-company-mutations";
import { deletionErrorMessage } from "./company-errors";

type Doomed = Readonly<{ id: string; name: string }>;

/** Gated behind retyping the company's name, because it cannot be undone. */
export function DeleteCompanyDialog({
  id,
  name,
  isOpen,
  onOpenChange,
}: Doomed &
  Readonly<{ isOpen: boolean; onOpenChange: (isOpen: boolean) => void }>) {
  return (
    <Dialog
      isOpen={isOpen}
      onOpenChange={onOpenChange}
      title={`Delete ${name}?`}
      role="alertdialog"
    >
      {({ close }) => <DeleteForm id={id} name={name} onCancel={close} />}
    </Dialog>
  );
}

function DeleteForm({
  id,
  name,
  onCancel,
}: Doomed & Readonly<{ onCancel: () => void }>) {
  const [typed, setTyped] = useState("");
  const deletion = useDeleteCompany(id);
  const leaving = deletion.isPending || deletion.isSuccess;

  return (
    <div className="flex flex-col gap-4">
      <p className="text-muted-foreground text-sm">
        Every community, session and library in it is deleted for everybody.
        This cannot be undone.
      </p>
      <TextInput
        label={`Type "${name}" to confirm`}
        value={typed}
        onChange={setTyped}
        placeholder={name}
      />
      {deletion.isError && (
        <p role="alert" className="text-danger-ink text-sm">
          {deletionErrorMessage(deletion.error)}
        </p>
      )}
      <DialogFooter>
        <Button variant="ghost" onPress={onCancel} isDisabled={leaving}>
          Cancel
        </Button>
        <Button
          variant="danger"
          isDisabled={typed !== name || leaving}
          onPress={() => deletion.mutate(typed)}
        >
          Delete
        </Button>
      </DialogFooter>
    </div>
  );
}
