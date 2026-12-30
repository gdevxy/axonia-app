import type { LucideIcon } from "lucide-react";
import {
  Bookmark,
  Handshake,
  Settings,
  UserRound,
  Users,
  Waypoints,
  Zap,
} from "lucide-react";
import { Outlet, useLocation } from "react-router-dom";

import { AppShell } from "@/components/patterns/AppShell";
import { globalContentMaxWidthClass } from "@/components/patterns/global-content-width";
import type { NavGroup, NavItem } from "@/components/patterns/nav-types";
import { ACCOUNT_SETTINGS } from "@/components/patterns/settings-nav";
import type { ShellTab } from "@/components/patterns/ShellTabBar";
import { OrganizationSwitcher } from "@/features/admin/ui/OrganizationSwitcher";
import { NotificationBell } from "@/features/communication/ui/NotificationBell";
import { useReportObservedZone } from "@/features/identity/api/use-time-zone";
import { useHasMentoring } from "@/features/mentoring/api/use-mentoring";
import {
  OnboardingAffordance,
  useOnboardingPath,
} from "@/features/onboarding/ui/OnboardingAffordance";
import { useVisitRecorder } from "@/features/onboarding/ui/use-visit-recorder";
import { cn } from "@/lib/cn";

// Builds a single NavItem, keeping the `end: true` + icon-size convention shared
// by every entry in the arrays below in one place instead of repeated per item.
function navItem(to: string, label: string, Icon: LucideIcon): NavItem {
  return {
    to,
    label,
    icon: <Icon size={20} />,
    end: true,
  };
}

// Communities is the one always-primary destination at the top.
const COMMUNITIES: NavItem = navItem("/communities", "Communities", Users);
// Settings opens Account settings directly; Organization settings (when the
// caller has any) and Documentation live behind the account menu instead. The
// settings route is registered as a sibling of GlobalShell, not nested under
// it (see app-routes.tsx), so this shell - and this tab bar - is never
// mounted on a `/settings/...` URL; there is no sub-page for this tab to stay
// lit on.
const SETTINGS: NavItem = navItem(`/${ACCOUNT_SETTINGS}`, "Settings", Settings);

// Personal participation. Everything configurable lives behind the account menu.
function activityGroup(hasMentoring: boolean): NavGroup {
  return {
    label: "Activity",
    items: [
      navItem("/me/impact", "My impact", Zap),
      navItem("/me/expertise", "My expertise", Waypoints),
      ...(hasMentoring
        ? [navItem("/me/mentoring", "My mentoring", Handshake)]
        : []),
      navItem("/me/saved", "Saved", Bookmark),
    ],
  };
}

function linkTab(item: NavItem): ShellTab {
  return {
    kind: "link",
    to: item.to,
    icon: item.icon,
    label: item.label,
    end: item.end ?? true,
  };
}

export function GlobalShell() {
  const location = useLocation();
  useVisitRecorder(useOnboardingPath());
  useReportObservedZone();

  const activity = activityGroup(useHasMentoring());

  const meTab: ShellTab = {
    kind: "menu",
    key: "me",
    icon: <UserRound size={20} />,
    label: "Me",
    isActive: location.pathname.startsWith("/me/"),
    sheetTitle: "Me",
    groups: [activity],
  };

  // Bar order: Communities · Me · Settings.
  const tabs: ShellTab[] = [linkTab(COMMUNITIES), meTab, linkTab(SETTINGS)];

  const mainClassName = cn(
    "mx-auto w-full flex-1 px-4 pt-6 pb-28 md:px-6 lg:px-8 lg:pt-10 lg:pb-16",
    globalContentMaxWidthClass(location.pathname),
  );

  return (
    <AppShell
      shell="global"
      identity={<OrganizationSwitcher />}
      places={{ label: "Primary", items: [COMMUNITIES, ...activity.items] }}
      actions={
        <>
          <OnboardingAffordance />
          <NotificationBell />
        </>
      }
      tabs={tabs}
      tabsAriaLabel="Primary"
      mainClassName={mainClassName}
    >
      <Outlet />
    </AppShell>
  );
}
