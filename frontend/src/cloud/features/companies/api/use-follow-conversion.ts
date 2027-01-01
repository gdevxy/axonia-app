import { partialMatchKey, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";

import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";

import { companyKeys } from "./query-keys";

/** An organization that turns from a community into a company keeps its id and changes all else, so
 *  whatever was read under it is read again, in the tab that converted and in any other. */
export function useFollowConversion() {
  const queryClient = useQueryClient();
  const { data: organization } = useCurrentOrganization();
  const before = useRef(organization);
  useEffect(() => {
    const was = before.current;
    before.current = organization;
    if (was?.kind !== "HUB" || organization?.kind !== "ENTERPRISE") return;
    if (was.id !== organization.id) return;
    void queryClient.invalidateQueries({
      predicate: ({ queryKey }) =>
        !partialMatchKey(queryKey, companyKeys.conversions()),
    });
  }, [organization, queryClient]);
}
