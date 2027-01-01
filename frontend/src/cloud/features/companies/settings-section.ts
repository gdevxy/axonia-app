import type { SettingsSection } from "@/edition";

import { invitePermissionGroup } from "./permission-group";

/** Adds no page of its own, only what the roles matrix offers for the invite link. */
export const companiesSettingsSection: SettingsSection = {
  group: { label: "Invitations", items: [] },
  pages: {},
  permissionGroup: invitePermissionGroup,
};
