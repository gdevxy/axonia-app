import { useMayInviteColleagues } from "@/cloud/features/companies/api/use-company";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useManagementAccess } from "@/features/community/api/use-management-access";

/**
 * Whether the reader may invite people here. A community of its own asks its management policy. In
 * a company the link opens every community, so the company decides, not this one's organizers.
 */
export function useMayInvite(slug: string): boolean {
  const { invite } = useManagementAccess(slug);
  const mayInviteColleagues = useMayInviteColleagues();
  const { data: organization } = useCurrentOrganization();
  return organization?.kind === "HUB" ? invite : mayInviteColleagues;
}
