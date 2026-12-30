import { renderHook } from "@testing-library/react";
import type { ReactNode } from "react";
import { describe, expect, it } from "vitest";

import { cloudEdition } from "@/cloud/edition";
import { ssoPermissionGroup } from "@/cloud/features/sso/permission-group";
import { EditionProvider } from "@/edition-context";
import { catalogForKind } from "@/features/admin/domain/edition-permissions";
import { usePermissionCatalog } from "@/features/admin/ui/use-permission-catalog";

function CloudEdition({ children }: Readonly<{ children: ReactNode }>) {
  return <EditionProvider edition={cloudEdition}>{children}</EditionProvider>;
}

function cloudCatalog() {
  return renderHook(() => usePermissionCatalog(), { wrapper: CloudEdition })
    .result.current;
}

describe("the Cloud's roles matrix", () => {
  it("draws nine groups, single sign-on beside the roles it feeds", () => {
    expect(cloudCatalog().groups.map((g) => g.label)).toEqual([
      "Workspace",
      "Communication",
      "Members",
      "Roles & access",
      "Single sign-on",
      "Directory sync",
      "Communities",
      "Catalog",
      "Data",
    ]);
  });

  it("offers the twenty-four permissions, nine of them enterprise-only", () => {
    const { entries } = cloudCatalog();

    expect(entries).toHaveLength(24);
    expect(entries.filter((p) => p.enterpriseOnly)).toHaveLength(9);
  });

  it("offers a hub five groups and fifteen permissions", () => {
    const hub = catalogForKind(cloudCatalog(), "HUB");

    expect(hub.groups).toHaveLength(5);
    expect(hub.entries).toHaveLength(15);
  });

  // The backend's CloudFrontendPermissionCatalogTest reads exactly the permission-group.ts files,
  // so a group contributed from anywhere else would escape it.
  it("takes its contributed groups only from the slices' permission-group files", () => {
    expect(
      cloudEdition.settingsSections.flatMap((s) =>
        s.permissionGroup === undefined ? [] : [s.permissionGroup],
      ),
    ).toEqual([ssoPermissionGroup]);
  });
});
