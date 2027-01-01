import type { PropsWithChildren } from "react";
import {
  Navigate,
  useLocation,
  useParams,
  useSearchParams,
} from "react-router-dom";

import { SigningIn } from "@/auth/SigningIn";
import { useIsOrgless } from "@/auth/use-is-orgless";
import { useFollowConversion } from "@/cloud/features/companies/api/use-follow-conversion";
import { useAutoEnterOrganization } from "@/cloud/features/hubs/ui/auto-enter-organization";
import { MembershipsLoadFailed } from "@/cloud/features/hubs/ui/MembershipsLoadFailed";
import {
  LINKED_ORGANIZATION_PARAM,
  useLinkedOrganization,
} from "@/cloud/features/hubs/ui/use-linked-organization";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";

// The landing decision: no org claim goes to the Discover lobby; an org claim lands by kind (a
// self-serve community IS its one community page; an enterprise gets the list).
export function CloudRootRedirect() {
  if (useIsOrgless()) return <Navigate to="/discover" replace />;
  return <KindLanding />;
}

function KindLanding() {
  const { data: organization, isError } = useCurrentOrganization();
  if (isError) return <Navigate to="/communities" replace />;
  if (organization === undefined) return null;
  return (
    <Navigate
      to={
        organization.kind === "HUB"
          ? `/communities/${organization.id}`
          : "/communities"
      }
      replace
    />
  );
}

/**
 * Holds a surface that needs an organization while the session has none yet.
 *
 * Every fresh sign-in arrives org-less, so a deep link that started the login (a bookmark, a
 * mailed link) lands on its page with a token the page cannot use. This enters the member's
 * organization and comes back to the same link, exactly as the lobby does for the root. An `?org=`
 * in the link names the organization to prefer, and failing that a `:slug`, which is the hub itself
 * for a hub's community.
 * When there is no organization to enter, or the entry was already tried, it renders what it
 * holds, which is where the open core sends the caller next.
 */
export function CloudShellGate({ children }: Readonly<PropsWithChildren>) {
  const orgless = useIsOrgless();
  const { pathname, search, hash } = useLocation();
  const { slug } = useParams();
  const [searchParams] = useSearchParams();
  const linkedId = searchParams.get(LINKED_ORGANIZATION_PARAM) ?? undefined;
  const returnTo = `${pathname}${search}${hash}`;
  const { entering, failure } = useAutoEnterOrganization(
    orgless,
    returnTo,
    linkedId ?? slug,
  );
  if (failure !== undefined) return <MembershipsLoadFailed query={failure} />;
  return entering ? <SigningIn /> : <>{children}</>;
}

/** Holds every signed-in page while a session scoped to one organization enters the one a link names,
 *  and keeps what they read in step with a community that becomes a company. */
export function CloudLinkedOrganizationGate({
  children,
}: Readonly<PropsWithChildren>) {
  useFollowConversion();
  const { pathname, search, hash } = useLocation();
  const [searchParams] = useSearchParams();
  const { switching } = useLinkedOrganization(
    searchParams.get(LINKED_ORGANIZATION_PARAM) ?? undefined,
    `${pathname}${search}${hash}`,
  );
  return switching ? <SigningIn /> : <>{children}</>;
}
