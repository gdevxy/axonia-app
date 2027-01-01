import { describe, expect, it } from "vitest";

import {
  organizationSettingsGroups,
  visibleGroups,
} from "@/components/patterns/settings-nav";

import { ssoPermissionGroup } from "./permission-group";
import { ssoSettingsSection } from "./settings-section";

const CLOUD = [ssoSettingsSection];

function labels(groups: ReturnType<typeof organizationSettingsGroups>) {
  return groups.flatMap((group) => group.items.map((item) => item.label));
}

describe("the company login in the Cloud's organization settings", () => {
  it("keeps the rail the Cloud had before the wizard moved", () => {
    expect(labels(organizationSettingsGroups("ENTERPRISE", CLOUD))).toEqual([
      "General",
      "Vocabulary",
      "Notifications",
      "Users",
      "Member names",
      "Roles",
      "Group access",
      "Company login",
      "Directory sync",
      "Data export",
    ]);
  });

  it("stays in a Hub's catalogue, where sso:read drops it", () => {
    const catalogue = organizationSettingsGroups("HUB", CLOUD);

    expect(labels(catalogue)).toContain("Company login");
    expect(
      labels(
        visibleGroups(catalogue, {
          can: (permission) => permission !== "sso:read",
        }),
      ),
    ).not.toContain("Company login");
  });

  it("roots every page at an item, and gives every item a page", () => {
    const paths = ssoSettingsSection.group.items.map((item) => item.path);

    expect(
      Object.keys(ssoSettingsSection.pages).every((page) =>
        paths.some((path) => page === path || page.startsWith(`${path}/`)),
      ),
    ).toBe(true);
    expect(paths.every((path) => path in ssoSettingsSection.pages)).toBe(true);
  });

  it("offers the roles matrix the permissions its pages are gated on", () => {
    expect(ssoSettingsSection.permissionGroup).toBe(ssoPermissionGroup);
    const offered = ssoPermissionGroup.permissions.map((p) => p.code);
    expect(offered).toEqual(["sso:read", "sso:write"]);
    expect(
      ssoSettingsSection.group.items
        .flatMap((item) => item.permissions ?? [])
        .every((code) => offered.includes(code)),
    ).toBe(true);
  });

  it("takes the address it had under admin to its own page", () => {
    expect(ssoSettingsSection.moved).toEqual([
      ["admin/login-methods", "settings/organization/login-methods"],
    ]);
  });
});
