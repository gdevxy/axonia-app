import { Switch } from "@/components/ui/Switch";

import { useCompany, useIsOwner } from "../api/use-company";
import { useSwitchInviteLinks } from "../api/use-company-mutations";
import { ownerActionErrorMessage } from "./company-errors";

/** Whether people may join the company by link, for its Owners to decide. */
export function InviteLinksSwitch() {
  const isOwner = useIsOwner();
  const { data: company } = useCompany();
  const change = useSwitchInviteLinks();
  if (!isOwner || company === undefined) return null;

  return (
    <div className="flex flex-col gap-3">
      <Switch
        label="Invite links"
        description="Anyone with the link can join. Switching off stops the current link."
        isSelected={change.isPending ? change.variables : company.inviteLinks}
        isDisabled={change.isPending}
        onChange={(enabled) => change.mutate(enabled)}
      />
      {change.isError && (
        <p role="alert" className="text-danger-ink text-sm">
          {ownerActionErrorMessage(change.error)}
        </p>
      )}
    </div>
  );
}
