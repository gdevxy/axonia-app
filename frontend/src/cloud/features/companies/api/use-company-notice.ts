import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";

import { httpConversionGateway } from "../adapters/http-conversion-gateway";
import { companyKeys } from "./query-keys";

const gateway = httpConversionGateway;

/** What this member has yet to be told about the company; nothing is asked inside a community of
 *  its own. */
export function useCompanyNotice() {
  const { data: organization } = useCurrentOrganization();
  return useQuery({
    queryKey: companyKeys.notice(),
    queryFn: () => gateway.notice(),
    enabled: organization?.kind === "ENTERPRISE",
    staleTime: Infinity,
  });
}

/** Gone from the screen at once; one the server did not hear of returns with the next visit. */
export function useCloseCompanyNotice() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => gateway.closeNotice(),
    onMutate: () => queryClient.setQueryData(companyKeys.notice(), null),
  });
}
