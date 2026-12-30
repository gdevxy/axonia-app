import type { OrganizationPickerProps } from "@/edition";

import { MembershipList } from "./MembershipList";
import { MembershipSelect } from "./MembershipSelect";
import { TenantSwitchPanel } from "./TenantSwitchPanel";

/** The Cloud's switch between a caller's organizations, drawn as the placement asks. */
export function OrganizationPicker({
  returnTo,
  layout,
}: OrganizationPickerProps) {
  if (layout === "select") return <MembershipSelect returnTo={returnTo} />;
  if (layout === "groups") return <TenantSwitchPanel returnTo={returnTo} />;
  return <MembershipList returnTo={returnTo} />;
}
