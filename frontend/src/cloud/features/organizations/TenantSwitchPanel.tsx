import { ArrowLeftRight, Compass, Plus } from "lucide-react";
import { useState } from "react";
import { useNavigate } from "react-router-dom";

import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { CreateHubDialog } from "@/cloud/features/hubs/ui/CreateHubDialog";
import { ListRow } from "@/components/patterns/ListRow";
import { Avatar } from "@/components/ui/Avatar";
import { Button } from "@/components/ui/Button";
import { SectionTitle } from "@/components/ui/SectionTitle";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import type { MyOrganization } from "@/features/admin/domain/my-organization";
import { orgHue } from "@/features/admin/ui/OrganizationSwitcher";
import { useDataRights } from "@/features/privacy/api/use-data-rights";

import { tenantSwitchGroups } from "./tenant-switch-groups";

function otherTenants(
  organizations: ReadonlyArray<MyOrganization>,
  currentId: string,
): MyOrganization[] {
  return organizations.filter((org) => org.id !== currentId);
}

interface SwitchGroupProps {
  heading: string;
  rows: ReadonlyArray<MyOrganization>;
  onSwitch: (id: string) => void;
}

/** One renderer for both the Communities and Organizations groups - the caller only
 *  renders this once a group is non-empty, so there is no empty-heading case here. */
function SwitchGroup({ heading, rows, onSwitch }: Readonly<SwitchGroupProps>) {
  return (
    <div className="flex flex-col gap-3">
      <SectionTitle>{heading}</SectionTitle>
      <div className="flex flex-col gap-2">
        {rows.map((org) => (
          <ListRow
            key={org.id}
            onPress={() => onSwitch(org.id)}
            leading={
              <Avatar
                name={org.name}
                hue={orgHue(org)}
                src={org.badgeUrl ?? null}
                className="size-9"
              />
            }
            title={org.name}
            trailing={
              <span className="text-primary-ink flex items-center gap-1.5 text-sm font-medium">
                <ArrowLeftRight size={14} aria-hidden />
                Switch
              </span>
            }
          />
        ))}
      </div>
    </div>
  );
}

function StartActions({
  onDiscover,
  onCreate,
}: Readonly<{ onDiscover: () => void; onCreate: () => void }>) {
  return (
    <div className="flex flex-wrap gap-2">
      <Button variant="secondary" onPress={onDiscover}>
        <Compass size={16} aria-hidden />
        Discover communities
      </Button>
      <Button variant="secondary" onPress={onCreate}>
        <Plus size={16} aria-hidden />
        Create
      </Button>
    </div>
  );
}

/**
 * The tenant page's switching: every other tenant the caller belongs to, in two groups by kind
 * (see {@link tenantSwitchGroups}) so a hub row never sits under an organization label or the
 * reverse, entered by the same round trip as every other picker. In a hub, and for whoever owns
 * their account in a company too, it also carries the two self-serve actions (Discover, Create).
 */
export function TenantSwitchPanel({
  returnTo,
}: Readonly<{ returnTo: string }>) {
  const auth = useAuth();
  const navigate = useNavigate();
  const { data: organization } = useCurrentOrganization();
  const { data: organizations } = useMyOrganizations();
  const { data: rights } = useDataRights();
  const [creating, setCreating] = useState(false);

  if (organization === undefined || organizations === undefined) return null;

  const groups = tenantSwitchGroups(
    otherTenants(organizations, organization.id),
    organization.kind,
  );

  return (
    <>
      {groups.map((group) => (
        <SwitchGroup
          key={group.key}
          heading={group.heading}
          rows={group.rows}
          onSwitch={(id) => enterOrganization(auth, id, returnTo)}
        />
      ))}
      {(organization.kind === "HUB" || rights?.ownsAccount === true) && (
        <StartActions
          onDiscover={() => void navigate("/discover")}
          onCreate={() => setCreating(true)}
        />
      )}
      <CreateHubDialog isOpen={creating} onOpenChange={setCreating} />
    </>
  );
}
