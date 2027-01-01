import {
  clearStoredActiveOrganizationId,
  forgetLastOrganization,
  organizationlessScope,
} from "@/auth/active-organization";
import type { Reauthorizer } from "@/auth/enter-organization";
import { setOrganizationOfflineHandler } from "@/auth/token";

/**
 * Leaves the active organization for good: forgets it and signs in again without one, which
 * reloads the app. `returnTo` defaults to the root, never the page left, which no longer answers.
 *
 * Requests still running behind the redirect are refused by the organization just left, and that
 * refusal must not replace the page on its way out.
 */
export function exitOrganization(auth: Reauthorizer, returnTo = "/"): void {
  setOrganizationOfflineHandler(undefined);
  clearStoredActiveOrganizationId();
  forgetLastOrganization();
  void auth.signinRedirect({
    scope: organizationlessScope(),
    state: { returnTo },
  });
}
