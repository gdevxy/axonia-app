import { useEffect, useState } from "react";

import {
  autoEnterAttempted,
  lastOrganizationId,
  markAutoEnterAttempted,
} from "@/auth/active-organization";
import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import type { MyOrganization } from "@/features/admin/domain/my-organization";
import { failedToLoad, type RetryableRead } from "@/lib/failed-to-load";

export type AutoEntry = Readonly<{
  entering: boolean;
  failure: RetryableRead | undefined;
}>;

/**
 * The Organization to land an Organization-less caller in, or undefined when the lobby is the
 * honest answer. A membership in the Organization the link names wins outright, then one in the
 * Organization this device was in last; otherwise:
 *
 * One membership means there is no choice to present. Several means there may be, but only
 * between hubs: the lobby is a place to discover and create communities, which is not what an
 * enterprise member signs in to do, and DiscoverGate already refuses them that screen one moment
 * later, as soon as their token names an Organization. So an enterprise membership wins over the
 * lobby and over any hub beside it - the first by name, which is the order `GET /me/organizations`
 * already sorts by. Several hubs and no employer is the one real choice, and no membership at all
 * is the newcomer: both belong in the lobby.
 *
 * An Organization without a `kind` has no registry row, so nothing in it could answer: it is never
 * entered, however it is named, and does not count as a membership here.
 */
function organizationToEnter(
  memberships: ReadonlyArray<MyOrganization>,
  preferredIds: ReadonlyArray<string | undefined>,
): MyOrganization | undefined {
  const organizations = memberships.filter(({ kind }) => Boolean(kind));
  const preferred = preferredIds
    .map((id) => organizations.find((organization) => organization.id === id))
    .find((organization) => organization !== undefined);
  if (preferred !== undefined) return preferred;
  if (organizations.length === 1) return organizations[0];
  return organizations.find(
    (organization) => organization.kind === "ENTERPRISE",
  );
}

/**
 * Lands an Organization-less caller straight in the Organization they belong in. Login never
 * guesses an Organization (an alias Keycloak does not know fails the whole authorize request with
 * `invalid_scope`), so every fresh sign-in arrives here Organization-less; membership from
 * `GET /me/organizations` - the one Organization-agnostic endpoint, readable without an `org`
 * claim - is the authoritative answer to "which one?". {@link organizationToEnter} picks it.
 *
 * `returnTo` is where the scoped session comes back to: the root by default, or the deep link the
 * caller signed in on, so a bookmark survives the round-trip. `preferredId` is the Organization
 * that link names, when it names one (a hub's community slug is its Organization id): a membership
 * in it wins over the rule above, or the link would come back under the wrong Organization.
 *
 * `entering` says an entry is in flight, so the caller can hold its render instead of flashing
 * the lobby for the moment before the redirect leaves. `failure` is set when the memberships could
 * not be read: with no answer there is nothing to enter and no honest lobby either, so the caller
 * says so and asks again through this observer. It holds through that retry (`failedToLoad`), so
 * the caller never swaps its failure for a hold and back, which would remount whatever observes
 * the memberships beneath it and ask again forever.
 */
export function useAutoEnterOrganization(
  orgless: boolean,
  returnTo = "/",
  preferredId?: string,
): AutoEntry {
  const auth = useAuth();
  const memberships = useMyOrganizations({ enabled: orgless });
  const organizations = memberships.data;
  const destination =
    orgless && organizations !== undefined
      ? organizationToEnter(organizations, [preferredId, lastOrganizationId()])
      : undefined;
  // The flag as it stood BEFORE this mount could set it, snapshotted once. Re-reading it every
  // render would flip us to "someone already tried" the instant our own effect fires, dropping
  // the caller to the lobby while their redirect is still in flight.
  const [attemptedBeforeMount] = useState(autoEnterAttempted);
  const entering = destination !== undefined && !attemptedBeforeMount;

  useEffect(() => {
    if (destination === undefined) return;
    if (autoEnterAttempted()) return;
    markAutoEnterAttempted();
    enterOrganization(auth, destination.id, returnTo);
  }, [auth, destination, returnTo]);

  if (orgless && failedToLoad(memberships)) {
    return { entering: false, failure: memberships };
  }
  // Pending membership holds the render, so the lobby never flashes before a redirect.
  const pending = orgless && organizations === undefined;
  return { entering: pending || entering, failure: undefined };
}
