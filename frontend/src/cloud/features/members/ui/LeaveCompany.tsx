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

  return (
    <div>
      <Button variant="danger-outline" onPress={() => setConfirming(true)}>
        <LogOut size={16} aria-hidden />
        Leave this company
      </Button>
      <LeaveCompanyDialog
        name={name}
        isOpen={confirming}
        onCancel={() => setConfirming(false)}
      />
    </div>
  );
}

export function LeaveCompanyDialog({
  name,
  isOpen,
  onCancel,
}: Readonly<{ name: string; isOpen: boolean; onCancel: () => void }>) {
  const leave = useLeaveCompany();
  return (
    <ConfirmActionDialog
      isOpen={isOpen}
      title={`Leave ${name}?`}
      body="Access ends at once. Contributions stay. An invite link or an Owner can bring this account back."
      error={leave.isError ? leavingErrorMessage(leave.error) : null}
      confirmLabel="Leave"
      isPending={leave.isPending || leave.isSuccess}
      onCancel={() => {
        leave.reset();
        onCancel();
      }}
      onConfirm={() => leave.mutate()}
    />
  );
}
