import {
  Navigate,
  Outlet,
  type RouteObject,
  useSearchParams,
} from "react-router-dom";

import { SigningIn } from "@/auth/SigningIn";
import { useIsOrgless } from "@/auth/use-is-orgless";
import { ConvertPage } from "@/cloud/features/companies/ui/ConvertPage";
import { useAutoEnterOrganization } from "@/cloud/features/hubs/ui/auto-enter-organization";
import { DiscoverPage } from "@/cloud/features/hubs/ui/DiscoverPage";
import { MembershipsLoadFailed } from "@/cloud/features/hubs/ui/MembershipsLoadFailed";
import { START_PARAM } from "@/cloud/features/hubs/ui/start-param";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useDataRights } from "@/features/privacy/api/use-data-rights";
import { stillLoading } from "@/lib/failed-to-load";

// Discover is the lobby outside every company. Org-less and HUB-scoped sessions are admitted (an
// org-less sign-in lands here; a hub reaches it through the switcher). Inside a company it opens
// for people who own their account; an account of the company is bounced to /communities. Fails
// closed: an unknown kind, or unknown rights, keep the caller out of the lobby.
//
// Every fresh sign-in arrives org-less (login never guesses an Organization scope), so the
// lobby is also where a caller with exactly one Organization is forwarded into it - the
// enterprise employee who belongs to no hub is that case, and never sees this screen.
// Whoever came to start a guild is the exception: any account may, so they are asked first and
// forwarded once the address no longer says so.
function DiscoverGate() {
  const isOrgless = useIsOrgless();
  const [searchParams] = useSearchParams();
  const { data: organization, isError } = useCurrentOrganization();
  const { entering, failure } = useAutoEnterOrganization(
    isOrgless && !searchParams.has(START_PARAM),
  );
  if (failure !== undefined) return <MembershipsLoadFailed query={failure} />;
  if (isOrgless) return entering ? <SigningIn /> : <Outlet />;
  if (isError) return <Navigate to="/communities" replace />;
  if (organization === undefined) return null;
  if (organization.kind === "HUB") return <Outlet />;
  return <OwnAccountGate />;
}

function OwnAccountGate() {
  const rights = useDataRights();
  if (stillLoading(rights)) return null;
  return rights.data?.ownsAccount === true ? (
    <Outlet />
  ) : (
    <Navigate to="/communities" replace />
  );
}

export const cloudAuthenticatedRoutes: RouteObject[] = [
  { path: "/home", element: <Navigate to="/" replace /> },
  {
    element: <DiscoverGate />,
    children: [{ path: "/discover", element: <DiscoverPage /> }],
  },
  { path: "/communities/:slug/company-space", element: <ConvertPage /> },
];
