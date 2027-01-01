import type { PermissionGroupContribution } from "@/features/admin/domain/edition-permissions";
import type { PermissionDef } from "@/features/admin/domain/permission-catalog";

const INVITE_PERMISSIONS: ReadonlyArray<PermissionDef> = [
  {
    code: "invite:write",
    group: "Invitations",
    action: "write",
    enterpriseOnly: true,
    label: "Invite people",
    description: "Copy and reset the link that lets people join.",
  },
];

/** Drawn in the roles matrix right after Members. The backend's
 *  CloudFrontendPermissionCatalogTest reads this file by its name. */
export const invitePermissionGroup: PermissionGroupContribution = {
  follows: "Members",
  permissions: INVITE_PERMISSIONS,
};
