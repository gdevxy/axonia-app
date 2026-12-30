import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";

import {
  activeOrganizationId,
  clearLinkedEntryAttempted,
  linkedEntryAttempted,
  markLinkedEntryAttempted,
} from "@/auth/active-organization";
import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { getAccessToken } from "@/auth/token";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { stillLoading } from "@/lib/failed-to-load";

export const LINKED_ORGANIZATION_PARAM = "org";

export type LinkedEntry = Readonly<{ switching: boolean }>;

/**
 * Moves a session scoped to one organization into the one a link names (`?org=`), when the caller
 * belongs to it, then drops the parameter once the tab is there. An org-less session is left to
 * the auto-enter. Each organization is tried once per tab, so an authorize that comes back in the
 * old organization renders the page instead of looping. Only arriving re-arms it: after a failed
 * entry, later links to that organization stay put.
 */
export function useLinkedOrganization(
  linkedId: string | undefined,
  returnTo: string,
): LinkedEntry {
  const where = whereabouts(linkedId, activeOrganizationId(getAccessToken()));
  const memberships = useMyOrganizations({ enabled: where === "elsewhere" });
  const attemptedBefore = useAttemptedBeforeLinking(linkedId);
  const open = where === "elsewhere" && !attemptedBefore;
  const isMember =
    memberships.data?.some((organization) => organization.id === linkedId) ===
    true;
  const entering = open && isMember;
  useEnterOnce(entering ? linkedId : undefined, returnTo);
  useDropLinkedParameter(where === "arrived" ? linkedId : undefined);
  return { switching: entering || (open && stillLoading(memberships)) };
}

/**
 * The guard as it stood before this link could set it, read once per linked organization. Our own
 * entry setting it must not flip the hold off while the redirect is in flight.
 */
function useAttemptedBeforeLinking(linkedId: string | undefined): boolean {
  const [snapshot, setSnapshot] = useState(() => snapshotOf(linkedId));
  if (snapshot.linkedId === linkedId) return snapshot.attempted;
  const next = snapshotOf(linkedId);
  setSnapshot(next);
  return next.attempted;
}

function snapshotOf(linkedId: string | undefined) {
  return {
    linkedId,
    attempted: linkedId !== undefined && linkedEntryAttempted(linkedId),
  };
}

type Whereabouts = "unlinked" | "arrived" | "elsewhere";

function whereabouts(
  linkedId: string | undefined,
  activeId: string | undefined,
): Whereabouts {
  if (linkedId === undefined || activeId === undefined) {
    return "unlinked";
  }
  return activeId === linkedId ? "arrived" : "elsewhere";
}

function useEnterOnce(organizationId: string | undefined, returnTo: string) {
  const auth = useAuth();
  useEffect(() => {
    if (organizationId === undefined) return;
    if (linkedEntryAttempted(organizationId)) return;
    markLinkedEntryAttempted(organizationId);
    enterOrganization(auth, organizationId, returnTo);
  }, [auth, organizationId, returnTo]);
}

function useDropLinkedParameter(arrivedIn: string | undefined) {
  const navigate = useNavigate();
  const location = useLocation();
  const { pathname, search, hash } = location;
  const state = location.state as unknown;
  useEffect(() => {
    if (arrivedIn === undefined) return;
    clearLinkedEntryAttempted(arrivedIn);
    const params = new URLSearchParams(search);
    params.delete(LINKED_ORGANIZATION_PARAM);
    const rest = params.toString();
    void navigate(
      { pathname, search: rest === "" ? "" : `?${rest}`, hash },
      { replace: true, state },
    );
  }, [arrivedIn, navigate, pathname, search, hash, state]);
}
