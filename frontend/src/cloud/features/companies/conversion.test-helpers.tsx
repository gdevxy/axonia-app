import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";

import type { CurrentOrganization } from "@/features/admin/domain/current-organization";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { renderInCompany } from "./company.test-helpers";
import type { Candidate } from "./domain/conversion";
import { ConvertPage } from "./ui/ConvertPage";

export const GUILD: CurrentOrganization = {
  id: "guild-id",
  name: "Platform Guild",
  kind: "HUB",
};
export const CONVERSION = "/axonia/hubs/guild-id/conversion";
/** Another community of the same person. */
export const CIRCLE: CurrentOrganization = {
  id: "circle-id",
  name: "Data Circle",
  kind: "HUB",
};

export function candidate(
  userId: string,
  displayName: string,
  more: Partial<Candidate> = {},
): Candidate {
  return {
    userId,
    displayName,
    avatarUrl: null,
    joinedAt: "2026-10-04T10:00:00Z",
    owner: false,
    ...more,
  };
}

export const ROBIN = candidate("sub-1", "Robin Vale", { owner: true });
export const AMARA = candidate("amara", "Amara Chen");
export const JONAS = candidate("jonas", "Jonas Lind");

export function conversionOf(
  members: readonly Candidate[],
  visibility: "PUBLIC" | "PRIVATE" = "PUBLIC",
) {
  return { communityName: "Platform Guild", visibility, members };
}

function Whereabouts() {
  return <p>at {useLocation().pathname}</p>;
}

export function renderConvertPage(
  routes: Record<string, unknown> = {},
  permissions: readonly string[] = ["organization:delete"],
  organization = GUILD,
  slug = GUILD.id,
) {
  return renderInCompany(
    <ThemeProvider>
      <MemoryRouter initialEntries={[`/communities/${slug}/company-space`]}>
        <Routes>
          <Route
            path="/communities/:slug/company-space"
            element={<ConvertPage />}
          />
          <Route path="*" element={<Whereabouts />} />
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
    {
      organization,
      permissions,
      routes: {
        "/axonia/me": {
          id: "sub-1",
          displayName: "Robin Vale",
          memberStatus: "PRESENT",
        },
        [CONVERSION]: conversionOf([AMARA, JONAS, ROBIN]),
        ...routes,
      },
    },
  );
}
