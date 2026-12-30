import { activeOrganizationId } from "@/auth/active-organization";
import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { getAccessToken } from "@/auth/token";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Select } from "@/components/ui/Select";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { failedToLoad, stillLoading } from "@/lib/failed-to-load";
import { useAnsweredAfterFailing } from "@/lib/use-answered-after-failing";

/** Every membership in one select; choosing another signs in again and comes back to `returnTo`. */
export function MembershipSelect({ returnTo }: Readonly<{ returnTo: string }>) {
  const auth = useAuth();
  const organizations = useMyOrganizations();
  const failed = failedToLoad(organizations);
  const recovered = useAnsweredAfterFailing(failed);
  const activeId = activeOrganizationId(getAccessToken()) ?? null;
  if (failed) {
    return (
      <LoadFailed
        inline
        message="Could not load the organizations."
        query={organizations}
      />
    );
  }
  return (
    <Select
      label="Organization"
      hideLabel
      value={activeId}
      options={(organizations.data ?? []).map((org) => ({
        id: org.id,
        label: org.name,
      }))}
      placeholder="Choose an organization"
      isLoading={stillLoading(organizations)}
      takesFocus={recovered}
      onChange={(id) => {
        if (id !== activeId) enterOrganization(auth, id, returnTo);
      }}
    />
  );
}
