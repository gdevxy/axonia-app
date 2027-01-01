import { useState } from "react";

import { LeaveCompanyDialog } from "@/cloud/features/members/ui/LeaveCompany";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";

import {
  useCloseCompanyNotice,
  useCompanyNotice,
} from "../api/use-company-notice";
import type { CompanyNotice } from "../domain/conversion";

function outcomeOf({ communityName, companyName }: CompanyNotice): string {
  return communityName === companyName
    ? `${companyName} is now a company space.`
    : `${communityName} now belongs to ${companyName}.`;
}

/** Tells a member once that their community now belongs to a company, and how to leave it. */
export function ConversionNotice() {
  const { data: notice } = useCompanyNotice();
  const close = useCloseCompanyNotice();
  const [leaving, setLeaving] = useState(false);
  if (notice == null) return null;

  return (
    <>
      <Dialog
        isOpen={!leaving}
        onOpenChange={() => close.mutate()}
        title={outcomeOf(notice)}
      >
        <p className="text-muted-foreground text-sm">
          Sessions and library stay. Only invited people can get in.
        </p>
        <DialogFooter>
          <Button variant="danger-outline" onPress={() => setLeaving(true)}>
            Leave this company
          </Button>
          <Button onPress={() => close.mutate()}>Close</Button>
        </DialogFooter>
      </Dialog>
      <LeaveCompanyDialog
        name={notice.companyName}
        isOpen={leaving}
        onCancel={() => setLeaving(false)}
      />
    </>
  );
}
