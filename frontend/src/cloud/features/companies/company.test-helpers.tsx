import type { ReactElement } from "react";

import type { CurrentOrganization } from "@/features/admin/domain/current-organization";
import { signInScopedTo } from "@/test/access-token";
import { stubFetchRoutes } from "@/test/fetch-routes";
import { renderInQueryClient } from "@/test/query-client";

import type { Company } from "./domain/company";

const NORTHWIND: CurrentOrganization = {
  id: "northwind-id",
  name: "Northwind",
  kind: "ENTERPRISE",
};

const OWNER = ["organization:delete", "invite:write"];
export const DAY_MS = 24 * 60 * 60 * 1000;

export type Situation = Readonly<{
  organization?: CurrentOrganization;
  permissions?: readonly string[];
  company?: Partial<Company>;
  routes?: Record<string, unknown>;
}>;

/** Answers the reads a company's own surfaces rest on, and renders one of them. */
export function renderInCompany(ui: ReactElement, situation: Situation = {}) {
  signInScopedTo(NORTHWIND.id);
  const spy = stubFetchRoutes({
    "/axonia/organizations/current": situation.organization ?? NORTHWIND,
    "/axonia/access/me": { permissions: situation.permissions ?? OWNER },
    "/axonia/companies/current": {
      openedByPerson: true,
      inviteLinks: true,
      companyLogin: false,
      loginConnected: false,
      ...situation.company,
    },
    ...situation.routes,
  });
  return { spy, ...renderInQueryClient(ui) };
}

/** Every request made, as method and path. */
export function requestsOf(spy: ReturnType<typeof stubFetchRoutes>): string[] {
  return spy.mock.calls.map(([input, init]) => {
    const url = input instanceof Request ? input.url : String(input);
    return `${init?.method ?? "GET"} ${new URL(url, "http://localhost").pathname}`;
  });
}
