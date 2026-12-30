import { describe, expect, it } from "vitest";

import type { MyOrganization } from "@/features/admin/domain/my-organization";

import { tenantSwitchGroups } from "./tenant-switch-groups";

function org(
  id: string,
  kind: MyOrganization["kind"],
  name = id,
): MyOrganization {
  return { id, name, kind };
}

describe("tenantSwitchGroups", () => {
  it("groups HUB rows under Communities and ENTERPRISE rows under Organizations", () => {
    const groups = tenantSwitchGroups(
      [org("globex", "ENTERPRISE"), org("rust", "HUB")],
      "ENTERPRISE",
    );
    expect(groups.map((g) => g.heading)).toEqual([
      "Organizations",
      "Communities",
    ]);
    expect(groups.find((g) => g.heading === "Communities")?.rows).toEqual([
      org("rust", "HUB"),
    ]);
    expect(groups.find((g) => g.heading === "Organizations")?.rows).toEqual([
      org("globex", "ENTERPRISE"),
    ]);
  });

  it("puts Communities first when the current tenant is a HUB", () => {
    const groups = tenantSwitchGroups(
      [org("globex", "ENTERPRISE"), org("rust", "HUB")],
      "HUB",
    );
    expect(groups.map((g) => g.heading)).toEqual([
      "Communities",
      "Organizations",
    ]);
  });

  it("puts Organizations first when the current tenant is an ENTERPRISE", () => {
    const groups = tenantSwitchGroups(
      [org("globex", "ENTERPRISE"), org("rust", "HUB")],
      "ENTERPRISE",
    );
    expect(groups.map((g) => g.heading)).toEqual([
      "Organizations",
      "Communities",
    ]);
  });

  it("omits a group with no rows entirely", () => {
    const groups = tenantSwitchGroups(
      [org("globex", "ENTERPRISE")],
      "ENTERPRISE",
    );
    expect(groups.map((g) => g.heading)).toEqual(["Organizations"]);
  });

  it("groups a null-kind row with Organizations", () => {
    const groups = tenantSwitchGroups([org("mystery", null)], "ENTERPRISE");
    expect(groups).toEqual([
      {
        key: "ORGANIZATION",
        heading: "Organizations",
        rows: [org("mystery", null)],
      },
    ]);
  });

  it("returns no groups when there are no other tenants", () => {
    expect(tenantSwitchGroups([], "ENTERPRISE")).toEqual([]);
  });
});
