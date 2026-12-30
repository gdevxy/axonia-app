import { LogOut } from "lucide-react";
import { useState } from "react";

import { ConfirmActionDialog } from "@/components/patterns/ConfirmActionDialog";
import { Button } from "@/components/ui/Button";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";

import { useLeaveCompany } from "../api/use-leave-company";
import { leavingErrorMessage } from "./membership-errors";

/** A community of its own is left from its menu instead. */
export function LeaveCompany() {
  const { data: organization } = useCurrentOrganization();
  if (organization?.kind !== "ENTERPRISE") return null;
  return <Leave name={organization.name} />;
}

function Leave({ name }: Readonly<{ name: string }>) {
  const [confirming, setConfirming] = useState(false);
  const leave = useLeaveCompany();

  function cancel() {
    leave.reset();
    setConfirming(false);
  }

  return (
    <div>
      <Button variant="danger-outline" onPress={() => setConfirming(true)}>
        <LogOut size={16} aria-hidden />
        Leave this company
      </Button>
      <ConfirmActionDialog
        isOpen={confirming}
        title={`Leave ${name}?`}
        body="Access ends at once. Contributions stay. Only an Owner can let this account back in."
        error={leave.isError ? leavingErrorMessage(leave.error) : null}
        confirmLabel="Leave"
        isPending={leave.isPending || leave.isSuccess}
        onCancel={cancel}
        onConfirm={() => leave.mutate()}
      />
    </div>
  );
}
