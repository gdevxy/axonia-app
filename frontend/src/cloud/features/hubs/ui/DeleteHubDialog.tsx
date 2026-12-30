import { useState } from "react";

import { exitOrganization } from "@/auth/exit-organization";
import { useAuth } from "@/auth/session";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextInput } from "@/components/ui/TextInput";
import type { CommunityDialogProps } from "@/edition";
import { communityErrorMessage } from "@/features/community/community-errors";
import { plural } from "@/lib/plural";

import { useDeleteHub } from "../api/use-delete-hub";

/**
 * The hub owner's exit path: deleting the hub organization deletes its one
 * community along with it, so this dialog speaks in community terms (the
 * product never says "hub") while the mutation underneath removes the
 * organization by its opaque id. Gated behind retyping the community's name,
 * because unlike archiving this cannot be undone. The name is the confirmation
 * because the organization id is an opaque token, not something a person could
 * retype.
 */
export function DeleteHubDialog({
  slug,
  community,
  isOpen,
  onOpenChange,
}: CommunityDialogProps) {
  return (
    <Dialog
      isOpen={isOpen}
      onOpenChange={onOpenChange}
      title="Delete this community?"
      role="alertdialog"
    >
      {({ close }) => (
        <DeleteForm
          slug={slug}
          name={community.name}
          memberCount={community.memberCount}
          onDeleted={close}
          onCancel={close}
        />
      )}
    </Dialog>
  );
}

function DeleteForm({
  slug,
  name,
  memberCount,
  onDeleted,
  onCancel,
}: Readonly<{
  slug: string;
  name: string;
  memberCount: number;
  onDeleted: () => void;
  onCancel: () => void;
}>) {
  const [confirmation, setConfirmation] = useState("");
  const auth = useAuth();
  const deleteHub = useDeleteHub(slug);
  const matches = confirmation === name;

  function confirmDelete() {
    deleteHub.mutate(undefined, {
      onSuccess: () => {
        onDeleted();
        exitOrganization(auth);
      },
    });
  }

  return (
    <div className="flex flex-col gap-4">
      <p className="text-muted-foreground text-sm">
        This permanently deletes{" "}
        <span className="text-foreground font-medium">{name}</span> for{" "}
        {memberCount === 1
          ? "its only member"
          : `all ${plural(memberCount, "member")}`}
        . Every session, artifact, and membership is erased, and this cannot be
        undone.
      </p>
      <TextInput
        label={`Type "${name}" to confirm`}
        value={confirmation}
        onChange={setConfirmation}
        placeholder={name}
      />
      {deleteHub.error != null && (
        <p role="alert" className="text-danger-ink text-sm">
          {communityErrorMessage(deleteHub.error)}
        </p>
      )}
      <DialogFooter>
        <Button variant="ghost" onPress={onCancel}>
          Cancel
        </Button>
        <Button
          variant="danger"
          isDisabled={!matches || deleteHub.isPending}
          onPress={confirmDelete}
        >
          Delete
        </Button>
      </DialogFooter>
    </div>
  );
}
