import { screen, within } from "@testing-library/react";

import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";

/** The react-query callbacks a call site passes as `mutate`'s second argument. */
export interface Handlers<T> {
  onSuccess: (data: T) => void;
  onError: (error: unknown) => void;
}

export const verifiedClaim: EmailDomainClaim = {
  domain: "acme.corp",
  recordName: "_axonia-verification.acme.corp",
  recordValue: "axonia-domain-verification=0123456789abcdef0123456789abcdef",
  verifiedAt: "2026-08-27T10:15:30Z",
  proofMethod: "DNS_TXT",
};

/** The Remove inside the confirmation, as opposed to the one on the row that opened it. */
export function confirmRemoval(): HTMLElement {
  return within(screen.getByRole("alertdialog")).getByRole("button", {
    name: "Remove",
  });
}
