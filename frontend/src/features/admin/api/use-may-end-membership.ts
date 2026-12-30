import { currentUserId } from "@/auth/current-user";
import { usePermissions } from "@/features/admin/api/use-permissions";

/** Whether to offer the edition's member removal for this person: to an Owner, whom a
 *  permission only Owners hold tells apart, for anybody but themselves. */
export function useMayEndMembership(userId: string): boolean {
  const { can } = usePermissions();
  return can("organization:delete") && userId !== currentUserId();
}
