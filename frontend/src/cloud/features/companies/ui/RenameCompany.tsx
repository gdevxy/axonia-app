import { Pencil } from "lucide-react";
import { type SubmitEvent, useState } from "react";

import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { IconButton } from "@/components/ui/IconButton";
import { TextInput } from "@/components/ui/TextInput";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";

import { useIsOwner } from "../api/use-company";
import { useRenameCompany } from "../api/use-company-mutations";
import { NAME_LIMIT } from "../domain/company";
import { ownerActionErrorMessage } from "./company-errors";

/** An Owner's way to give the company another name. A community has its name elsewhere. */
export function RenameCompany() {
  const isOwner = useIsOwner();
  const { data: organization } = useCurrentOrganization();
  const [renaming, setRenaming] = useState(false);
  if (!isOwner || organization?.kind !== "ENTERPRISE") return null;

  return (
    <>
      <IconButton label="Rename company" onPress={() => setRenaming(true)}>
        <Pencil aria-hidden />
      </IconButton>
      <Dialog
        isOpen={renaming}
        onOpenChange={setRenaming}
        title="Rename company"
      >
        {({ close }) => (
          <RenameForm current={organization.name} onDone={close} />
        )}
      </Dialog>
    </>
  );
}

function RenameForm({
  current,
  onDone,
}: Readonly<{ current: string; onDone: () => void }>) {
  const [typed, setTyped] = useState(current);
  const rename = useRenameCompany();
  const name = typed.trim();
  const isNew = name !== "" && name !== current;

  const submit = (event: SubmitEvent) => {
    event.preventDefault();
    if (isNew && !rename.isPending) rename.mutate(name, { onSuccess: onDone });
  };

  return (
    <form onSubmit={submit} className="flex flex-col gap-5">
      <TextInput
        label="Company"
        value={typed}
        onChange={setTyped}
        isRequired
        maxLength={NAME_LIMIT}
      />
      {rename.isError && (
        <p role="alert" className="text-danger-ink text-sm">
          {ownerActionErrorMessage(rename.error)}
        </p>
      )}
      <DialogFooter>
        <Button variant="ghost" onPress={onDone} isDisabled={rename.isPending}>
          Cancel
        </Button>
        <Button type="submit" isPending={rename.isPending} isDisabled={!isNew}>
          Rename
        </Button>
      </DialogFooter>
    </form>
  );
}
