import { useState } from "react";

import { ConfirmActionDialog } from "@/components/patterns/ConfirmActionDialog";
import { Checkbox } from "@/components/ui/Checkbox";
import type { MemberRemovalProps } from "@/edition";

import { useRemoveMember } from "../api/use-member-removal";
import { removalErrorMessage } from "./membership-errors";

/** The link is reset unless the Owner says otherwise: the person may still hold it and pass it on. */
export function RemoveMemberDialog({
  userId,
  name,
  resettableInvites,
  onClose,
}: MemberRemovalProps &
  Readonly<{ resettableInvites: boolean; onClose: () => void }>) {
  const [resetInvites, setResetInvites] = useState(true);
  const remove = useRemoveMember();

  return (
    <ConfirmActionDialog
      isOpen
      title={`Remove ${name}?`}
      body="Access ends at once, until an Owner lets them back in. Contributions stay."
      error={remove.isError ? removalErrorMessage(remove.error) : null}
      confirmLabel="Remove"
      isPending={remove.isPending}
      onCancel={onClose}
      onConfirm={() =>
        remove.mutate(
          { userId, resetInvites: resettableInvites && resetInvites },
          { onSuccess: onClose },
        )
      }
    >
      {resettableInvites && (
        <Checkbox
          label="Reset the invite link"
          isSelected={resetInvites}
          onChange={setResetInvites}
          isDisabled={remove.isPending}
        />
      )}
    </ConfirmActionDialog>
  );
}
