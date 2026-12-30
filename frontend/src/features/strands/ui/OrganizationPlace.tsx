import { Outlet } from "react-router-dom";

import { useOrganizationPlace } from "@/features/strands/api/use-organization-nerve";

/** The organization's nerve behind the pages it wraps. */
export function OrganizationPlace() {
  useOrganizationPlace();
  return <Outlet />;
}
