import { Fragment } from "react";

import { activeOrganizationId } from "@/auth/active-organization";
import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { getAccessToken } from "@/auth/token";
import {
  SettingsCard,
  SettingsDivider,
  SettingsRow,
} from "@/components/patterns/SettingsCard";
import { Avatar } from "@/components/ui/Avatar";
import { Button } from "@/components/ui/Button";
import { StatusChip } from "@/components/ui/StatusChip";
import { useAccessMe } from "@/features/admin/api/use-access-me";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import type { HeldRole } from "@/features/admin/domain/access";
import type { MyOrganization } from "@/features/admin/domain/my-organization";
import { orgHue } from "@/features/admin/ui/OrganizationSwitcher";
import { RoleChip } from "@/features/admin/ui/RoleChip";

const KIND_LABEL: Record<string, string> = {
  ENTERPRISE: "Organization",
  HUB: "Hub",
};

function kindLabel(kind: MyOrganization["kind"]): string {
  return KIND_LABEL[kind ?? ""] ?? "Organization";
}

interface OrganizationRowProps {
  org: MyOrganization;
  isCurrent: boolean;
  onSwitch: () => void;
  // undefined while /access/me is still in flight; a resolved, possibly empty,
  // array once the roles for the current organization are known.
  roles: readonly HeldRole[] | undefined;
}

// The baseline word stands for no binding at all, so there is no id to tint it by. Role ids
// come from a positive sequence, which leaves 0 outside that space: the chip gets a stable
// colour that is never some particular role's.
const BASELINE_HUE_KEY = 0;

function RoleChips({ roles }: Readonly<{ roles: readonly HeldRole[] }>) {
  if (roles.length === 0) {
    return <RoleChip roleName="Member" roleId={BASELINE_HUE_KEY} via="USER" />;
  }
  return (
    <>
      {roles.map((role) => (
        <RoleChip
          key={role.id}
          roleName={role.name}
          roleId={role.id}
          via="USER"
        />
      ))}
    </>
  );
}

function OrganizationRow({
  org,
  isCurrent,
  onSwitch,
  roles,
}: Readonly<OrganizationRowProps>) {
  return (
    <SettingsRow>
      <Avatar
        name={org.name}
        hue={orgHue(org)}
        src={org.badgeUrl ?? null}
        className="size-9"
      />
      <span className="flex min-w-0 flex-1 flex-wrap items-center justify-between gap-x-3 gap-y-1.5">
        <span className="flex min-w-0 flex-col">
          <span className="text-foreground text-sm font-semibold break-words">
            {org.name}
          </span>
          <span className="text-muted-foreground text-xs">
            {kindLabel(org.kind)}
          </span>
        </span>
        {isCurrent ? (
          <span className="flex flex-wrap items-center gap-1.5">
            {roles !== undefined && <RoleChips roles={roles} />}
            <StatusChip tone="success" label="Current" />
          </span>
        ) : (
          <Button
            variant="ghost"
            size="sm"
            onPress={onSwitch}
            className="text-sm font-medium"
          >
            Switch
          </Button>
        )}
      </span>
    </SettingsRow>
  );
}

/**
 * The organizations a member belongs to, one row per membership: the active one marked
 * current, every other offering a switch that comes back to `returnTo`. Renders nothing
 * while membership is still loading and nothing for an identity with no organization - a
 * loading list must not flash an empty card, and an identity with none has nothing to list.
 *
 * The current row alone also names the roles held there, since /access/me answers
 * only for that organization. While that query is in flight the row still renders,
 * just without a role chip, so an unresolved answer never guesses "Member".
 */
export function MembershipList({ returnTo }: Readonly<{ returnTo: string }>) {
  const auth = useAuth();
  const { data: organizations } = useMyOrganizations();
  const { data: accessMe } = useAccessMe();
  const activeId = activeOrganizationId(getAccessToken());

  if (organizations === undefined || organizations.length === 0) return null;

  return (
    <SettingsCard title="Organizations">
      {organizations.map((org, index) => (
        <Fragment key={org.id}>
          {index > 0 && <SettingsDivider />}
          <OrganizationRow
            org={org}
            isCurrent={org.id === activeId}
            onSwitch={() => enterOrganization(auth, org.id, returnTo)}
            roles={accessMe?.roles}
          />
        </Fragment>
      ))}
    </SettingsCard>
  );
}
