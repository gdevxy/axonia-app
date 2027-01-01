import { Trash2 } from "lucide-react";
import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";

import { useCompany, useIsOwner } from "../api/use-company";
import { LOGIN_FIRST } from "./company-errors";
import { DeleteCompanyDialog } from "./DeleteCompanyDialog";

/** An Owner's way to delete a company that a person opened. */
export function DeleteCompany() {
  const isOwner = useIsOwner();
  const { data: organization } = useCurrentOrganization();
  const { data: company } = useCompany();
  const [confirming, setConfirming] = useState(false);
  if (!isOwner || organization === undefined) return null;
  if (company?.openedByPerson !== true) return null;

  return (
    <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
      <Button
        variant="danger-outline"
        isDisabled={company.loginConnected}
        onPress={() => setConfirming(true)}
      >
        <Trash2 size={16} aria-hidden />
        Delete this company
      </Button>
      {company.loginConnected && (
        <p className="text-muted-foreground text-sm">{LOGIN_FIRST}</p>
      )}
      <DeleteCompanyDialog
        id={organization.id}
        name={organization.name}
        isOpen={confirming}
        onOpenChange={setConfirming}
      />
    </div>
  );
}
