import { Navigate, useParams } from "react-router-dom";

import { useIsOrgless } from "@/auth/use-is-orgless";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { usePermissions } from "@/features/admin/api/use-permissions";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";
import { useCommunity } from "@/features/community/api/use-communities";
import { communityHue } from "@/features/community/ui/community-accent";
import { useMe } from "@/features/identity/api/use-me";
import { failedToLoad, retryOfFailed } from "@/lib/failed-to-load";
import { kindHue } from "@/lib/kind-hue";
import { OrganizationEntry } from "@/routes/organization-entry";
import { OrganizationLoadFailed } from "@/routes/organization-load-failed";

import { useIsOwner } from "../api/use-company";
import {
  type CommunityConversion,
  useConversion,
  useConvertCommunity,
} from "../api/use-conversion";
import { CompanyCeremony } from "./CompanyCeremony";
import type { HousedCommunity } from "./CompanyHome";
import { ConvertForm } from "./ConvertForm";
import { ConvertFrame } from "./ConvertFrame";

/** The page on which an Owner turns their community into a company. */
export function ConvertPage() {
  if (useIsOrgless()) return <OrganizationEntry fallback="/discover" />;
  return <InOrganization />;
}

/** Stands for the community its address names and no other. The session can move to another one
 *  while the page is open, from another tab. A community's slug is its organization's id. */
function InOrganization() {
  const { slug = "" } = useParams();
  const organization = useCurrentOrganization();
  if (failedToLoad(organization)) {
    return <OrganizationLoadFailed query={organization} />;
  }
  if (organization.data === undefined) return null;
  const { id } = organization.data;
  if (id !== slug) return <Navigate to={`/communities/${slug}`} replace />;
  return <OfOrganization key={id} organization={organization.data} />;
}

/** From the press on, the organization may be a company already, and the page stays for the
 *  ceremony. */
function OfOrganization({
  organization,
}: Readonly<{ organization: CurrentOrganization }>) {
  const { id, kind } = organization;
  const conversion = useConvertCommunity(organization);
  const permissions = usePermissions();
  const isOwner = useIsOwner();
  const housed = useHousedCommunity(organization);
  const { company, isPending, isInDoubt } = conversion;
  if (company === undefined && !isPending && !isInDoubt) {
    if (kind !== "HUB") return <Navigate to="/communities" replace />;
    if (permissions.isLoading) return null;
    if (permissions.isError) {
      return (
        <ConvertFrame communityId={id} community={housed}>
          <LoadFailed
            inline
            message="Could not load the permissions."
            query={permissions.retry}
          />
        </ConvertFrame>
      );
    }
    if (!isOwner) return <Navigate to={`/communities/${id}`} replace />;
  }
  return <OwnCommunity id={id} housed={housed} conversion={conversion} />;
}

function useHousedCommunity({
  id,
  name,
}: CurrentOrganization): HousedCommunity {
  const { data: community } = useCommunity(id);
  return {
    name: community?.name ?? name,
    hue: community === undefined ? kindHue(name) : communityHue(community),
    badgeUrl: community?.badgeUrl ?? null,
  };
}

function OwnCommunity({
  id,
  housed,
  conversion,
}: Readonly<{
  id: string;
  housed: HousedCommunity;
  conversion: CommunityConversion;
}>) {
  const read = useConversion(id);
  const me = useMe();
  if (failedToLoad(read) || failedToLoad(me)) {
    return (
      <ConvertFrame communityId={id} community={housed}>
        <LoadFailed
          inline
          message="Could not load the members."
          query={retryOfFailed([read, me])}
        />
      </ConvertFrame>
    );
  }
  if (read.data === undefined || me.data === undefined) {
    return (
      <ConvertFrame communityId={id} community={housed}>
        <p className="text-muted-foreground">Loading…</p>
      </ConvertFrame>
    );
  }
  const community = { ...housed, name: read.data.communityName };
  if (conversion.company !== undefined) {
    return (
      <CompanyCeremony
        companyName={conversion.company.name}
        community={community}
      />
    );
  }
  return (
    <ConvertFrame communityId={id} community={community}>
      <ConvertForm
        community={read.data}
        callerId={me.data.id}
        conversion={conversion}
      />
    </ConvertFrame>
  );
}
