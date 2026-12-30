import type { Community } from "@/features/community/domain/community";
import type { CommunityNavAccess } from "@/features/community/ui/community-shell-nav";

/** What the conditional places read: stewardship access, and the community's mentoring switch for a member. */
export function useCommunityNavAccess(
  access: Pick<CommunityNavAccess, "curation" | "health"> & { member: boolean },
  community: Community | undefined,
): CommunityNavAccess {
  return {
    curation: access.curation,
    health: access.health,
    mentoring: community?.mentoringEnabled === true && access.member,
  };
}
