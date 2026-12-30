import { useContributionPolicyQuery } from "@/features/community/api/use-contribution-policy";
import { useMyMembership } from "@/features/community/api/use-membership";
import type { HelpRights } from "@/features/health/domain/help";

/** What the reader may do about the community's health; undefined until it is known. */
export function useHelpRights(slug: string): HelpRights | undefined {
  const membership = useMyMembership(slug);
  const policy = useContributionPolicyQuery(slug);
  if (membership.isLoading || policy.isLoading) return undefined;
  const role = membership.data?.role;
  const organizer = role === "ORGANIZER";
  return {
    takePart: role !== undefined,
    schedule:
      organizer || (role === "MEMBER" && policy.data?.canStartSeries === true),
    close: organizer,
  };
}
