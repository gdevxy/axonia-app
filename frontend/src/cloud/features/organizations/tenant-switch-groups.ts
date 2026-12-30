import type { MyOrganization } from "@/features/admin/domain/my-organization";
import type { OrganizationKind } from "@/features/admin/domain/permission-catalog";

type TenantGroupKey = "HUB" | "ORGANIZATION";

export interface TenantSwitchGroup {
  key: TenantGroupKey;
  heading: string;
  rows: MyOrganization[];
}

/**
 * Buckets the caller's other tenants by kind for the tenant settings page's switch
 * area: HUB rows group under Communities, everything else - ENTERPRISE, and null (an
 * RLS-scoped tenant whose registry row this caller can't see) - groups under
 * Organizations. The current tenant's own kind leads the order. A bucket left empty
 * is dropped rather than rendered as an empty heading.
 */
export function tenantSwitchGroups(
  others: ReadonlyArray<MyOrganization>,
  currentKind: OrganizationKind,
): TenantSwitchGroup[] {
  const communities: MyOrganization[] = [];
  const organizations: MyOrganization[] = [];
  for (const org of others) {
    if (org.kind === "HUB") {
      communities.push(org);
    } else {
      organizations.push(org);
    }
  }

  const communityGroup: TenantSwitchGroup = {
    key: "HUB",
    heading: "Communities",
    rows: communities,
  };
  const organizationGroup: TenantSwitchGroup = {
    key: "ORGANIZATION",
    heading: "Organizations",
    rows: organizations,
  };
  const ordered =
    currentKind === "HUB"
      ? [communityGroup, organizationGroup]
      : [organizationGroup, communityGroup];

  return ordered.filter((group) => group.rows.length > 0);
}
