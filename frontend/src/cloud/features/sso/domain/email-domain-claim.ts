import { z } from "zod";

/**
 * One Organization's claim on an email domain. A domain routes sign-in only once `verifiedAt` is
 * set: until then the connection may name it, and the identity broker is never told about it.
 */
export const emailDomainClaimSchema = z.object({
  domain: z.string(),
  recordName: z.string(),
  recordValue: z.string(),
  verifiedAt: z.string().nullable(),
  /**
   * How ownership was proved, and null while the domain is still unproved. Kept beside
   * `verifiedAt` rather than folded into it because the two proofs carry different weight: a TXT
   * record needs control of the domain's DNS zone, a directory stamp only needs a directory
   * Microsoft vouches for, which is why the second one is confined to `*.onmicrosoft.com`.
   */
  proofMethod: z.enum(["DNS_TXT", "MICROSOFT_DIRECTORY"]).nullable(),
});

export type EmailDomainClaim = z.infer<typeof emailDomainClaimSchema>;

export const verificationResultSchema = z.object({ verified: z.boolean() });

export type VerificationResult = z.infer<typeof verificationResultSchema>;
