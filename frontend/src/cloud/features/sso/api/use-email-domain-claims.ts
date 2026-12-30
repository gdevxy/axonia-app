import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";

const gateway = httpSsoGateway;

export function useEmailDomainClaims() {
  return useQuery({
    queryKey: ssoKeys.emailDomainClaims(),
    queryFn: () => gateway.listEmailDomainClaims(),
  });
}

/**
 * Every write against a claim invalidates the same two reads, so the wiring is declared once and
 * shared - including by the directory proof, which lives in its own file.
 */
export function useClaimMutation<TVariables, TData>(
  run: (variables: TVariables) => Promise<TData>,
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: run,
    onSuccess: () => {
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.emailDomainClaims(),
      });
      // A verification also changes which domains the identity broker is told to route, which is
      // what a connection row shows.
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.connections(),
      });
    },
  });
}

export function useClaimEmailDomain() {
  return useClaimMutation((domain: string) => gateway.claimEmailDomain(domain));
}

export function useVerifyEmailDomain() {
  return useClaimMutation((domain: string) =>
    gateway.verifyEmailDomain(domain),
  );
}

export function useRevokeEmailDomainClaim() {
  return useClaimMutation((domain: string) =>
    gateway.revokeEmailDomainClaim(domain),
  );
}
