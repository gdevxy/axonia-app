import type { PropsWithChildren } from "react";

import { useIsOrgless } from "@/auth/use-is-orgless";
import {
  DIRECTORY_SYNC_PATH,
  GROUP_ACCESS_PATH,
} from "@/components/patterns/settings-nav";
import { WithheldSections } from "@/components/patterns/withheld-sections";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { stillLoading } from "@/lib/failed-to-load";

import { useCompany } from "../api/use-company";

const NONE: ReadonlySet<string> = new Set();
const NEED_A_LOGIN: ReadonlySet<string> = new Set([
  GROUP_ACCESS_PATH,
  DIRECTORY_SYNC_PATH,
]);

/** Keeps the pages that build on a company login out of the settings until there is one. A read
 *  that failed withholds nothing. */
export function CompanyLoginGate({ children }: Readonly<PropsWithChildren>) {
  const orgless = useIsOrgless();
  const organization = useCurrentOrganization();
  const company = useCompany();
  if (!orgless && stillLoading(organization)) return null;
  if (organization.data?.kind === "ENTERPRISE" && stillLoading(company)) {
    return null;
  }
  return (
    <WithheldSections
      value={company.data?.companyLogin === false ? NEED_A_LOGIN : NONE}
    >
      {children}
    </WithheldSections>
  );
}
