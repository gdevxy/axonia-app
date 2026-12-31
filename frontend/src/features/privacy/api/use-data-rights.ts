import { useQuery } from "@tanstack/react-query";

import { useIsOrgless } from "@/auth/use-is-orgless";
import { httpPrivacyGateway } from "@/features/privacy/adapters/http-privacy-gateway";
import { privacyKeys } from "@/features/privacy/api/query-keys";

const gateway = httpPrivacyGateway;

/** What the caller may do with their own data in the organization of this session. A person with
 *  no organization holds every right over their own account, so nothing is asked for them. */
export function useDataRights() {
  return useQuery({
    queryKey: privacyKeys.dataRights(),
    queryFn: () => gateway.dataRights(),
    enabled: !useIsOrgless(),
  });
}
