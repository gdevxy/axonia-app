import { useState } from "react";
import { useNavigate } from "react-router-dom";

import { useDeleteSsoConnection } from "@/cloud/features/sso/api/use-sso-mutations";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";

const CONSEQUENCE =
  "This permanently removes the connection. Nobody will be able to sign in through it.";

/**
 * Deleting a connection, on the connection's own page rather than on the index.
 *
 * The index row is one link and offers no action at all, so the only place a destructive one can
 * honestly sit is beside the connection it destroys, where the readiness chip and every checked
 * fact are on screen to be read first. On success there is no page left to stay on, so it returns
 * to the index.
 */
export function DeleteConnectionAction({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const navigate = useNavigate();
  const remove = useDeleteSsoConnection();
  const [isConfirming, setIsConfirming] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function confirm() {
    setError(null);
    remove.mutate(connection.id, {
      onSuccess: () => {
        setIsConfirming(false);
        void navigate("..", { relative: "path" });
      },
      onError: (e) =>
        setError(messageOf(e, "The connection could not be deleted.")),
    });
  }

  return (
    <>
      <Button
        variant="danger-outline"
        size="sm"
        onPress={() => {
          setError(null);
          setIsConfirming(true);
        }}
      >
        Delete
      </Button>
      <Dialog
        isOpen={isConfirming}
        onOpenChange={setIsConfirming}
        title={`Delete “${connection.displayName}”?`}
        role="alertdialog"
      >
        {({ close }) => (
          <div className="flex flex-col gap-4">
            <p className="text-muted-foreground text-sm">{CONSEQUENCE}</p>
            <ErrorLine message={error} />
            <DialogFooter>
              <Button variant="ghost" onPress={close}>
                Cancel
              </Button>
              <Button
                variant="danger"
                onPress={confirm}
                isDisabled={remove.isPending}
              >
                Delete
              </Button>
            </DialogFooter>
          </div>
        )}
      </Dialog>
    </>
  );
}
