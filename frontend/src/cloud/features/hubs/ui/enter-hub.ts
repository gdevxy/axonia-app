import { activeOrganizationId } from "@/auth/active-organization";
import {
  enterOrganization,
  type Reauthorizer,
} from "@/auth/enter-organization";
import { getAccessToken } from "@/auth/token";

/**
 * Open an organization (hub or enterprise) the caller already belongs to.
 * Opening needs a token scoped to it: when it is already the active
 * Organization, a plain navigation to the root suffices - the Cloud's root redirect
 * (cloud/organization-gates.tsx) then lands by kind (hub → its community page,
 * enterprise → /communities), so this stays kind-agnostic. Otherwise fall
 * back to the {@link enterOrganization} re-authorization round-trip.
 */
export function openHub(
  auth: Reauthorizer,
  navigate: (path: string) => void | Promise<void>,
  id: string,
): void {
  if (id === activeOrganizationId(getAccessToken())) {
    void navigate("/");
    return;
  }
  enterOrganization(auth, id);
}
