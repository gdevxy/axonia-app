import { useEffect, useRef, useState } from "react";
import type { Location } from "react-router-dom";
import { Link, Outlet, useLocation, useParams } from "react-router-dom";

import { AppShell } from "@/components/patterns/AppShell";
import { Breadcrumb, type Crumb } from "@/components/patterns/Breadcrumb";
import { liftCurtain } from "@/components/patterns/ceremony/curtain";
import type { NavItem } from "@/components/patterns/nav-types";
import { Logo } from "@/components/ui/Logo";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { NotificationBell } from "@/features/communication/ui/NotificationBell";
import { useCommunity } from "@/features/community/api/use-communities";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import type { Community } from "@/features/community/domain/community";
import {
  accentVariables,
  useDocumentAccent,
} from "@/features/community/ui/community-accent";
import { CrumbSetterProvider } from "@/features/community/ui/community-chrome";
import {
  communityPlaces,
  communityTabs,
  placeOf,
  subPlaces,
  withCapture,
} from "@/features/community/ui/community-shell-nav";
import { CommunityIdentityChip } from "@/features/community/ui/CommunityIdentityChip";
import { CommunitySwitcher } from "@/features/community/ui/CommunitySwitcher";
import { CommunityUnavailable } from "@/features/community/ui/CommunityUnavailable";
import {
  contentMaxWidthClass,
  contentMeasureClass,
} from "@/features/community/ui/content-width";
import { SubPlaces } from "@/features/community/ui/SubPlaces";
import { useCommunityNavAccess } from "@/features/community/ui/use-community-nav-access";
import { VisitingFrame } from "@/features/community/ui/VisitingBar";
import { FindAction } from "@/features/find/ui/FindAction";
import {
  CaptureButton,
  CaptureDialog,
  CaptureTab,
} from "@/features/knowledge/ui/CaptureAction";
import {
  useAssignOnboarding,
  useOnboarding,
} from "@/features/onboarding/api/use-onboarding";
import {
  OnboardingAffordance,
  useOnboardingPath,
} from "@/features/onboarding/ui/OnboardingAffordance";
import { useVisitRecorder } from "@/features/onboarding/ui/use-visit-recorder";
import { useGuildPlace } from "@/features/strands/api/use-guild-nerve";
import { StrandLightStage } from "@/features/strands/ui/StrandLightStage";
import { useStrandLight } from "@/features/strands/ui/use-strand-light";
import { cn } from "@/lib/cn";
import { failedToLoad } from "@/lib/failed-to-load";

// Kept outside CommunityShell so the hub/enterprise branch stays out of its eslint `complexity`.
function CommunityIdentity({
  isHub,
  community,
}: Readonly<{ isHub: boolean; community: Community }>) {
  if (isHub) return <CommunityIdentityChip current={community} />;
  return (
    <div className="flex min-w-0 items-center gap-2">
      <Link
        to="/communities"
        aria-label="All communities"
        className="focus-visible:ring-focus-ring hidden shrink-0 rounded-md outline-none focus-visible:ring-2 sm:block lg:hidden xl:block"
      >
        <Logo size={34} />
      </Link>
      <CommunitySwitcher current={community} />
    </div>
  );
}

/** Where a page below one of the places stands; a place itself is named by the bar already. */
function PlaceTrail({
  crumbs,
  parent,
}: Readonly<{ crumbs: readonly Crumb[]; parent: NavItem | undefined }>) {
  const belowAPlace = parent !== undefined || crumbs.length > 1;
  if (crumbs.length === 0 || !belowAPlace) return null;
  return (
    <Breadcrumb
      className="mb-5"
      items={[
        ...(parent === undefined
          ? []
          : [{ label: parent.label, to: parent.to }]),
        ...crumbs,
      ]}
    />
  );
}

// Fires the one assignment POST a person's first arrival in a community needs. The ref is keyed
// by slug rather than a bare boolean, because React Router reuses this same CommunityShell
// element across a `:slug` change - it never remounts on navigation between communities - so a
// boolean ref would survive the navigation and permanently suppress assignment for the rest of
// the SPA session. Keying by slug re-arms the guard on every new community while still stopping a
// double fire for the SAME slug: the ref is set synchronously in the same tick as the `mutate`
// call, so a re-render while the request is still in flight cannot observe a stale "not yet
// pending" read and fire a second one. `slug` is passed as "" until the community has resolved,
// which doubles as the "not ready yet" branch of the guard.
function useAssignOnboardingOnArrival(slug: string): void {
  const { data } = useOnboarding();
  const { mutate } = useAssignOnboarding();
  const firedFor = useRef<string | null>(null);

  useEffect(() => {
    if (firedFor.current === slug) return;
    if (slug === "" || data?.state !== "NEVER_ASSIGNED") return;
    firedFor.current = slug;
    mutate(slug);
  }, [slug, data?.state, mutate]);
}

/** A ceremony departing for this community darkened the page; a failure must still be seen. */
function useLiftCurtainOnFailure(failed: boolean): void {
  useEffect(() => {
    if (failed) {
      liftCurtain();
    }
  }, [failed]);
}

/** Pages about the community's own settings stand on plain ground, like every other setting. */
function isPlain(base: string, pathname: string): boolean {
  return ["edit", "look-and-feel", "settings"].some((page) =>
    pathname.startsWith(`${base}/${page}`),
  );
}

function mainClass(pathname: string): string {
  return cn(
    "mx-auto w-full flex-1 px-4 pt-6 pb-28 md:px-6 lg:px-8 lg:pt-10 lg:pb-16",
    contentMaxWidthClass(pathname),
  );
}

function Measured({
  pathname,
  search,
}: Readonly<Pick<Location, "pathname" | "search">>) {
  const measure = contentMeasureClass(pathname, search);
  if (measure === undefined) return <Outlet />;
  return (
    <div className={measure}>
      <Outlet />
    </div>
  );
}

export function CommunityShell() {
  const { slug = "" } = useParams();
  const location = useLocation();
  const { pathname } = location;
  const light = useStrandLight();
  const query = useCommunity(slug);
  const { data: community } = query;
  const [crumbs, setCrumbs] = useState<Crumb[]>([]);
  const [capturing, setCapturing] = useState(false);
  const access = useManagementAccess(slug);
  const navAccess = useCommunityNavAccess(access, community);
  const { data: organization } = useCurrentOrganization();
  const isHub = organization?.kind === "HUB";
  useAssignOnboardingOnArrival(community === undefined ? "" : slug);
  // The inline scope below dresses this shell's own tree; this dresses the document, which is
  // what every portalled overlay - the onboarding panel among them - actually inherits from.
  useDocumentAccent(community);
  const base = `/communities/${slug}`;
  const plain = community === undefined || isPlain(base, pathname);
  useGuildPlace(plain ? "" : slug);
  const path = useOnboardingPath();
  // A page that could not be opened was not seen.
  useVisitRecorder(community === undefined ? null : path);
  const failed = failedToLoad(query);
  useLiftCurtainOnFailure(failed);

  if (failed) {
    return <CommunityUnavailable query={query} />;
  }
  if (community === undefined) {
    return (
      <div className="bg-background text-foreground flex min-h-full items-center justify-center">
        <p className="text-muted-foreground">Loading…</p>
      </div>
    );
  }

  const places = communityPlaces(base, navAccess);
  const openCapture = () => setCapturing(true);

  return (
    <div
      data-community-scope
      className="contents"
      style={accentVariables(community)}
    >
      <AppShell
        shell="community"
        identity={<CommunityIdentity isHub={isHub} community={community} />}
        places={{ label: "Community", items: places }}
        trail={
          <>
            <PlaceTrail crumbs={crumbs} parent={placeOf(places, pathname)} />
            <SubPlaces pages={subPlaces(base, navAccess, location)} />
          </>
        }
        actions={
          <>
            <FindAction slug={slug} />
            <OnboardingAffordance />
            <NotificationBell />
            <CaptureButton slug={slug} onPress={openCapture} />
          </>
        }
        tabs={withCapture(
          communityTabs(places, pathname),
          <CaptureTab slug={slug} onPress={openCapture} />,
        )}
        tabsAriaLabel="Community sections"
        mainClassName={mainClass(pathname)}
      >
        <CrumbSetterProvider value={setCrumbs}>
          <VisitingFrame name={community.name} slug={slug}>
            <StrandLightStage towards={light.towards}>
              <Measured pathname={pathname} search={location.search} />
            </StrandLightStage>
          </VisitingFrame>
        </CrumbSetterProvider>
      </AppShell>
      <CaptureDialog
        slug={slug}
        isOpen={capturing}
        onOpenChange={setCapturing}
        onAdded={light.send}
      />
    </div>
  );
}
