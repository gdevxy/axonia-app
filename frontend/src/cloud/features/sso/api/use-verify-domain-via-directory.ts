import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { useClaimMutation } from "@/cloud/features/sso/api/use-email-domain-claims";

/**
 * The second proof path: Microsoft vouching for a domain its own directory issued.
 *
 * A refusal comes back as `verified: false` rather than as an error, exactly as an unpublished
 * TXT record does, so the caller decides what the two mean - see `canVouchForDomain`, which keeps
 * the action off any domain this route would refuse.
 */
export function useVerifyDomainViaDirectory() {
  return useClaimMutation((domain: string) =>
    httpSsoGateway.verifyEmailDomainViaDirectory(domain),
  );
}
