import { useEdition } from "@/edition-context";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useManagementAccess } from "@/features/community/api/use-management-access";

/**
 * Whether the reader may invite people here: invites are a self-serve concern, open only in
 * hub-kind organizations, for whoever the management policy lets invite, and only where the
 * edition supplies the dialog.
 */
export function useMayInvite(slug: string): boolean {
  const { CommunityInvite } = useEdition();
  const { invite } = useManagementAccess(slug);
  const { data: organization } = useCurrentOrganization();
  return CommunityInvite !== null && invite && organization?.kind === "HUB";
}
