import type { PermissionGroupContribution } from "@/features/admin/domain/edition-permissions";
import type { PermissionDef } from "@/features/admin/domain/permission-catalog";

const SSO_PERMISSIONS: ReadonlyArray<PermissionDef> = [
  {
    code: "sso:read",
    group: "Single sign-on",
    action: "read",
    enterpriseOnly: true,
    label: "View SSO connections",
    description: "See SAML/OIDC login connections.",
  },
  {
    code: "sso:write",
    group: "Single sign-on",
    action: "write",
    enterpriseOnly: true,
    label: "Manage SSO connections",
    description: "Configure SAML/OIDC single sign-on.",
  },
];

/** The company login's permissions, drawn in the roles matrix right after Roles & access. The backend's
 *  CloudFrontendPermissionCatalogTest reads this file by its name. */
export const ssoPermissionGroup: PermissionGroupContribution = {
  follows: "Roles & access",
  permissions: SSO_PERMISSIONS,
};
