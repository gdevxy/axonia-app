import type { Page } from "@playwright/test";

import { E2E_USER_ID, stubShell } from "../api";
import { paged, stubReads } from "../community-home";
import { lobbyItem, stubLobby } from "../lobby-support";

export const GUILD_ID = "default";
export const GENERAL = `/communities/${GUILD_ID}/settings/organization/general`;
export const CONVERT = `/communities/${GUILD_ID}/company-space`;
const CONVERSION = `/axonia/hubs/${GUILD_ID}/conversion`;
const ORGANIZATION = "/axonia/organizations/current";
const NOTICE = "/axonia/companies/current/notice";

const guild = {
  id: 1,
  slug: GUILD_ID,
  name: "Platform Guild",
  kindId: 1,
  kind: "Guild",
  description: "Platform engineering in practice",
  status: "ACTIVE",
  memberCount: 3,
  mentoringEnabled: false,
  accentColor: "#8b5cf6",
  createdAt: "2026-05-31T10:00:00Z",
  updatedAt: "2026-05-31T10:00:00Z",
};

export function person(
  userId: string,
  displayName: string,
  joinedAt: string,
  owner = false,
) {
  return { userId, displayName, avatarUrl: null, joinedAt, owner };
}

export const AMARA = person("amara", "Amara Chen", "2026-11-20T10:00:00Z");
export const JONAS = person("jonas", "Jonas Lind", "2026-09-02T10:00:00Z");
export const DEV = person(
  E2E_USER_ID,
  "Dev User",
  "2026-05-31T10:00:00Z",
  true,
);
export const LATE = person("late", "Priya Nair", "2026-12-31T10:00:00Z");

interface Answer {
  readonly status: number;
  readonly body: unknown;
}

export const converted = (name: string): Answer => ({
  status: 200,
  body: { id: GUILD_ID, name, communitySlug: GUILD_ID },
});
export const membersChanged = (members: readonly unknown[]): Answer => ({
  status: 409,
  body: { status: 409, code: "members_changed", members },
});

/** The community becomes Northwind, and nothing comes back to say so. */
export const lost: Answer = { status: 0, body: null };

/** A public community whose Owner is signed in. Each conversion asked for takes the next of
 *  `answers`; one that succeeds makes the same organization a company. */
export async function stubConversion(
  page: Page,
  {
    members = [AMARA, JONAS, DEV],
    answers = [],
    lostLooks = 0,
    notice = null,
  }: Readonly<{
    members?: readonly unknown[];
    answers?: readonly Answer[];
    /** How many reads of the organization fail after the first conversion asked for. */
    lostLooks?: number;
    notice?: unknown;
  }> = {},
): Promise<unknown[]> {
  const sent: unknown[] = [];
  const next = [...answers];
  let looks = lostLooks;
  const state = { kind: "HUB", name: "Platform Guild", notice };
  if (notice !== null)
    Object.assign(state, { kind: "ENTERPRISE", name: "Northwind" });

  await stubReads(page, {
    [`/axonia/communities/${GUILD_ID}`]: guild,
    "/axonia/communities": paged([{ ...guild, role: "ORGANIZER" }]),
    "/axonia/me/onboarding": { state: "COMPLETED" },
    "/axonia/lobby/rhythm": [],
  });
  await stubLobby(page, {
    billboard: [],
    shelves: [
      {
        key: "JOINED",
        items: [lobbyItem({ name: "Platform Guild", role: "ORGANIZER" })],
      },
    ],
  });
  await stubShell(page, {
    permissions: ["organization:delete", "invite:write"],
  });
  const organization = () => ({
    id: GUILD_ID,
    name: state.name,
    kind: state.kind,
    memberCount: members.length,
  });
  const reads: Record<string, () => unknown> = {
    [ORGANIZATION]: organization,
    "/axonia/me/organizations": () => [organization()],
    "/axonia/companies/current": () => ({
      openedByPerson: true,
      inviteLinks: false,
      companyLogin: false,
      loginConnected: false,
    }),
    [CONVERSION]: () => ({
      communityName: "Platform Guild",
      visibility: "PUBLIC",
      members,
    }),
    [NOTICE]: () => ({ notice: state.notice }),
  };
  await page.route("**/axonia/**", (route) => {
    const request = route.request();
    const { pathname } = new URL(request.url());
    const read = request.method() === "GET" ? reads[pathname] : undefined;
    return read ? route.fulfill({ json: read() }) : route.fallback();
  });
  await page.route(`**${ORGANIZATION}`, (route) => {
    const isLost = sent.length > 0 && looks > 0;
    if (isLost) looks -= 1;
    return isLost ? route.abort() : route.fallback();
  });
  await page.route(`**${NOTICE}`, (route) => {
    if (route.request().method() !== "DELETE") return route.fallback();
    state.notice = null;
    return route.fulfill({ status: 204 });
  });
  await page.route(`**${CONVERSION}`, (route) => {
    const request = route.request();
    if (request.method() !== "POST") return route.fallback();
    sent.push(request.postDataJSON());
    const answer = next.shift() ?? { status: 500, body: { status: 500 } };
    if (answer === lost) {
      Object.assign(state, { kind: "ENTERPRISE", name: "Northwind" });
      return route.abort();
    }
    if (answer.status === 200) {
      const { name } = answer.body as { name: string };
      Object.assign(state, { kind: "ENTERPRISE", name });
    }
    return route.fulfill({ status: answer.status, json: answer.body });
  });
  return sent;
}

/** The Owner may do in a community what the Organization's kind allows there. */
export async function stubOwnerOfCommunity(page: Page): Promise<void> {
  await page.route("**/axonia/access/me", (route) =>
    route.fulfill({ json: { permissions: ["organization:delete"] } }),
  );
}

/** Another Owner makes it Northwind, and nothing tells this tab. */
export async function convertElsewhere(page: Page): Promise<void> {
  const company = {
    id: GUILD_ID,
    name: "Northwind",
    kind: "ENTERPRISE",
    memberCount: 3,
  };
  const answers: Record<string, unknown> = {
    [ORGANIZATION]: company,
    "/axonia/me/organizations": [company],
    "/axonia/access/me": {
      permissions: ["organization:delete", "community:create", "invite:write"],
    },
    "/axonia/companies/current": {
      openedByPerson: true,
      inviteLinks: true,
      companyLogin: false,
      loginConnected: false,
    },
    "/axonia/companies/current/invite-link": { link: null },
  };
  await page.route("**/axonia/**", (route) => {
    const { pathname } = new URL(route.request().url());
    if (pathname === CONVERSION)
      return route.fulfill({ status: 404, json: { status: 404 } });
    const json = answers[pathname];
    return json === undefined ? route.fallback() : route.fulfill({ json });
  });
}
