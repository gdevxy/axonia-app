import type { ReactNode } from "react";
import { Navigate } from "react-router-dom";

import { useIsOrgless } from "@/auth/use-is-orgless";
import { PageHeader } from "@/components/patterns/PageHeader";
import { PageLoadFailed } from "@/components/patterns/PageLoadFailed";
import { ACCOUNT_SETTINGS } from "@/components/patterns/settings-nav";
import { PrivacySettingsPage } from "@/features/privacy/ui/PrivacySettingsPage";
import { OrganizationEntry } from "@/routes/organization-entry";
import {
  useOwnDataRights,
  useResolvedBase,
} from "@/routes/settings-routes.hooks";

function ToAccountOverview({ base }: Readonly<{ base: string }>) {
  const resolvedBase = useResolvedBase(base);
  return <Navigate to={`${resolvedBase}/${ACCOUNT_SETTINGS}`} replace />;
}

/** Refused to an account that belongs to a company, regardless of permission. A hard refresh
 *  straight onto the route must never eject the caller before their rights have resolved, and a
 *  read that failed is said on the page. */
export function AccountPrivacyRoute({ base }: Readonly<{ base: string }>) {
  const { dataRights, canExport, isLoading, orgless, failure } =
    useOwnDataRights();
  if (failure !== undefined) {
    return (
      <PageLoadFailed
        title="Privacy"
        message="Could not load the privacy settings."
        query={failure}
      />
    );
  }
  if (isLoading) {
    return (
      <div className="flex flex-col gap-10">
        <PageHeader title="Privacy" />
        <p className="text-muted-foreground text-sm">Loading…</p>
      </div>
    );
  }
  if (!dataRights) return <ToAccountOverview base={base} />;
  return <PrivacySettingsPage canExport={canExport} personal={orgless} />;
}

/** Profile, API keys and Notifications are held per organization: a session with none enters one first,
 *  and a person who has none is sent to the account overview. */
export function AccountOrganizationRoute({
  base,
  children,
}: Readonly<{ base: string; children: ReactNode }>) {
  const resolvedBase = useResolvedBase(base);
  if (useIsOrgless()) {
    return (
      <OrganizationEntry fallback={`${resolvedBase}/${ACCOUNT_SETTINGS}`} />
    );
  }
  return <>{children}</>;
}
