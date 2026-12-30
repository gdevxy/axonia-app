import { KeyRound } from "lucide-react";

import { ORGANIZATION_SETTINGS } from "@/components/patterns/settings-nav";
import type { SettingsSection } from "@/edition";

import { ssoPermissionGroup } from "./permission-group";
import { ConnectionDetailPage } from "./ui/ConnectionDetailPage";
import { LoginMethodsPage } from "./ui/LoginMethodsPage";

const LOGIN_METHODS_PATH = "login-methods";

/**
 * The login methods wizard, in People & access between Group access and Directory sync, where it
 * has always sat. Gated on `sso:read`, which only an Enterprise role holds, so a Hub's catalogue
 * keeps the row and its permission filter drops it. A connection's own URL sits below the page.
 */
export const ssoSettingsSection: SettingsSection = {
  group: {
    label: "People & access",
    items: [
      {
        path: LOGIN_METHODS_PATH,
        label: "Login methods",
        icon: KeyRound,
        permissions: ["sso:read"],
        nested: true,
      },
    ],
  },
  joins: "people-and-access",
  pages: {
    [LOGIN_METHODS_PATH]: LoginMethodsPage,
    [`${LOGIN_METHODS_PATH}/:connectionId`]: ConnectionDetailPage,
  },
  moved: [
    ["admin/login-methods", `${ORGANIZATION_SETTINGS}/${LOGIN_METHODS_PATH}`],
  ],
  permissionGroup: ssoPermissionGroup,
};
