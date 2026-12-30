import { ArrowLeft, Settings, Users } from "lucide-react";
import { Focusable, TooltipTrigger } from "react-aria-components";
import { Link, Outlet } from "react-router-dom";

import { useIsOrgless } from "@/auth/use-is-orgless";
import { AppShell } from "@/components/patterns/AppShell";
import type { SettingsGroup } from "@/components/patterns/settings-nav";
import { toNavGroups } from "@/components/patterns/settings-nav";
import {
  BACK_LABEL,
  useAppReturnPath,
} from "@/components/patterns/settings-return";
import type { ShellTab } from "@/components/patterns/ShellTabBar";
import { Tooltip } from "@/components/ui/Tooltip";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { OrganizationSwitcher } from "@/features/admin/ui/OrganizationSwitcher";
import { NotificationBell } from "@/features/communication/ui/NotificationBell";
import { useCommunities } from "@/features/community/api/use-communities";
import { CommunityIdentityChip } from "@/features/community/ui/CommunityIdentityChip";
import {
  OnboardingAffordance,
  useOnboardingPath,
} from "@/features/onboarding/ui/OnboardingAffordance";
import { useVisitRecorder } from "@/features/onboarding/ui/use-visit-recorder";
import { failedToLoad } from "@/lib/failed-to-load";

interface SettingsShellProps {
  /** Absolute prefix of this surface, e.g. `/settings/organization`. */
  base: string;
  title: string;
  /** Where leaving settings lands when there is nothing to go back to. Also the bottom
   *  tab bar's back tab, which stays a fixed destination: a tab names a place, while the
   *  arrow above means "back". */
  backTo: string;
  /** Short name of `backTo`, for that tab. The caller states it per surface (e.g.
   *  "Communities" at the top level) rather than SettingsShell guessing from the path. A
   *  hub session passes the generic "Community" rather than fetching the community's own
   *  name here: that would add a network dependency to route wiring purely for a label. */
  backTabLabel: string;
  groups: ReadonlyArray<SettingsGroup>;
}

/** A hub's tenant identity, resolved without needing a community route param: a hub
 *  organization holds exactly one community, and the community list is already scoped to
 *  the caller's own organization (the same RLS boundary every other community read goes
 *  through), so it always resolves to that one row - whether settings was entered from the
 *  top level or from underneath the community itself. */
function HubTenantIdentity() {
  const communities = useCommunities({ page: 0, size: 1 });
  // The shell gate already holds the hub's organization, the same tenant under the name it
  // carries there, so it is named rather than nothing; nothing community-only is guessed.
  if (failedToLoad(communities)) {
    return <OrganizationSwitcher />;
  }
  const current = communities.data?.content[0];
  if (current === undefined) return null;
  return <CommunityIdentityChip current={current} />;
}

/** The same identity every other shell shows at the left of its bar, picked by the same kind rule
 *  CommunityShell uses. Identity only: it switches nothing. */
function TenantIdentity() {
  const { data: organization } = useCurrentOrganization();
  if (organization === undefined) return null;
  if (organization.kind === "HUB") {
    return <HubTenantIdentity />;
  }
  return <OrganizationSwitcher />;
}

/**
 * The way out of settings, and the name of the mode you are in. Deliberately not a
 * breadcrumb: a trail asserts containment, and settings is contained by nothing -
 * `/settings/organization/users` is a sibling of the app's own routes, reached from the
 * account menu rather than by drilling down, so any first crumb would invent a parent.
 */
function SettingsHeading({
  backTo,
  title,
}: Readonly<{ backTo: string; title: string }>) {
  // Genuinely back: whatever the member was doing when they entered settings, not a
  // fixed list. `backTo` is the fallback for a session with nothing to go back to - a
  // bookmark, a reload, or one of the legacy /admin/* paths opened cold.
  const to = useAppReturnPath(backTo);
  const label = BACK_LABEL;
  const back = (
    <Link
      to={to}
      aria-label={label}
      className="text-muted-foreground hover:text-foreground hover:bg-surface-sunken focus-visible:ring-focus-ring -ml-2.5 flex size-11 shrink-0 items-center justify-center rounded-full transition-colors outline-none focus-visible:ring-2"
    >
      <ArrowLeft size={20} aria-hidden />
    </Link>
  );
  return (
    <div className="flex min-w-0 items-center gap-1">
      <TooltipTrigger delay={300}>
        <Focusable>{back}</Focusable>
        <Tooltip placement="bottom">{label}</Tooltip>
      </TooltipTrigger>
      <span className="font-display text-foreground min-w-0 truncate text-base font-semibold tracking-tight">
        {title}
      </span>
    </div>
  );
}

/**
 * Settings have more sections than a bar holds, so they stand in a list beside the page. Below
 * `md` there is no list, and the sections are reached through SettingsOverview instead.
 */
export function SettingsShell({
  base,
  title,
  backTo,
  backTabLabel,
  groups,
}: Readonly<SettingsShellProps>) {
  useVisitRecorder(useOnboardingPath());
  // Notifications are held per organization; the Discover lobby shows no bell either.
  const bell = useIsOrgless() ? null : <NotificationBell />;

  const navGroups = toNavGroups(groups, base);
  const tabs: ShellTab[] = [
    {
      kind: "link",
      to: backTo,
      icon: <Users size={20} />,
      label: backTabLabel,
      // Exact match: `backTo` is an ancestor of every settings URL, so without
      // `end` this tab would prefix-match and stay lit across all of settings.
      end: true,
    },
    {
      kind: "link",
      to: base,
      icon: <Settings size={20} />,
      label: "Settings",
      // Prefix match: lights up on the overview and on every section beneath it.
      end: false,
    },
  ];

  return (
    <AppShell
      shell="settings"
      identity={
        <>
          <SettingsHeading backTo={backTo} title={title} />
          <div className="border-border hidden border-l pl-4 md:block">
            <TenantIdentity />
          </div>
        </>
      }
      places={{ label: "Settings", items: [] }}
      side={navGroups}
      actions={
        <>
          <OnboardingAffordance />
          {bell}
        </>
      }
      tabs={tabs}
      tabsAriaLabel="Settings"
      mainClassName="min-w-0 flex-1 px-4 pt-6 pb-28 md:px-8 lg:pb-16"
    >
      <Outlet />
    </AppShell>
  );
}
