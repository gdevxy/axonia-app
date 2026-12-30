import { adminKeys } from "@/features/admin/api/query-keys";

// Under the admin root, so a role or group change that refreshes every admin read refreshes these too.
export const ssoKeys = {
  connections: () => [...adminKeys.all, "sso-connections"] as const,
  connection: (id: number) => [...adminKeys.all, "sso-connection", id] as const,
  successionLinks: (id: number, params?: { q: string; page: number }) =>
    [...adminKeys.all, "succession-links", id, params ?? {}] as const,
  spMetadata: () => [...adminKeys.all, "sp-metadata"] as const,
  emailDomainClaims: () => [...adminKeys.all, "email-domain-claims"] as const,
};
