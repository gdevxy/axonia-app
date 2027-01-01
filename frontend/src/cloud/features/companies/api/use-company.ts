import { useQuery } from "@tanstack/react-query";

import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { usePermissions } from "@/features/admin/api/use-permissions";

import { httpCompaniesGateway } from "../adapters/http-companies-gateway";
import { companyKeys } from "./query-keys";

const gateway = httpCompaniesGateway;

/** The company of this session; nothing is asked inside a community of its own. */
export function useCompany() {
  const { data: organization } = useCurrentOrganization();
  return useQuery({
    queryKey: companyKeys.current(),
    queryFn: () => gateway.current(),
    enabled: organization?.kind === "ENTERPRISE",
  });
}

/** Whether the caller is an Owner, whom a permission only Owners hold tells apart. */
export function useIsOwner(): boolean {
  return usePermissions().can("organization:delete");
}

/** Whether the caller may hand out the company's invite link. */
export function useMayInviteColleagues(): boolean {
  const { can } = usePermissions();
  const { data: company } = useCompany();
  return can("invite:write") && company?.inviteLinks === true;
}
