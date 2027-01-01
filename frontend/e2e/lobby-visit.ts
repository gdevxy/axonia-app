import type { Page } from "@playwright/test";
import { expect } from "@playwright/test";

import { member, shellOfCommunity, SLUG, stubReads } from "./community-home";
import { lobbyItem, lobbyItems, stubLobby } from "./lobby-support";

const inTwoDays = new Date(Date.now() + 2 * 86_400_000).toISOString();

const upNext = {
  title: "Exactly once, really",
  scheduledAt: inTwoDays,
  hasTime: true,
  zone: "Europe/Zurich",
};

const kafka = lobbyItem({
  id: 31,
  slug: "kafka-circle",
  name: "Kafka Circle",
  nextSessionThisWeek: true,
  nextSession: upNext,
});

/** A community and a session whose names take every line they are given. */
export const atLength = lobbyItem({
  id: 31,
  slug: "kafka-circle",
  nextSessionThisWeek: true,
  name: "Developer Experience and Platform Reliability Engineering Guild",
  nextSession: {
    ...upNext,
    title: "Zuverlaessigkeitsengineeringarbeitsgruppenabschlussveranstaltung",
  },
});

export const joinable = lobbyItem({
  description: "Where the backend people meet",
});

const lobby = {
  billboard: [],
  shelves: [
    {
      key: "JOINED",
      items: [
        lobbyItem({
          id: 21,
          slug: "frontend-guild",
          name: "Frontend Guild",
          role: "MEMBER",
        }),
      ],
    },
    { key: "THIS_WEEK", items: [kafka] },
    { key: "GROWING", items: lobbyItems(41, 3, { joinedLast30Days: 5 }) },
    { key: "OTHERS", items: [joinable, ...lobbyItems(51, 5)] },
  ],
};

export const rhythm = [
  {
    communityId: 21,
    slug: "frontend-guild",
    name: "Frontend Guild",
    months: [{ month: "2026-03", sessions: 5 }],
  },
  {
    communityId: 31,
    slug: "kafka-circle",
    name: "Kafka Circle",
    months: [{ month: "2026-05", sessions: 7 }],
  },
];

/** Opens the front page of an organization whose communities `met`. */
export async function visitLobby(
  page: Page,
  met = rhythm,
  title = "12 sessions held, 2 communities, one memory",
  {
    permissions = [],
    next = kafka,
  }: { permissions?: string[]; next?: unknown } = {},
): Promise<void> {
  await stubReads(page, {
    ...shellOfCommunity,
    [`/axonia/communities/${SLUG}/members`]: { ...member, role: "MEMBER" },
    "/axonia/lobby/rhythm": met,
  });
  await page.route("**/axonia/access/me", (route) =>
    route.fulfill({ json: { permissions } }),
  );
  const shelves = lobby.shelves.map((shelf) =>
    shelf.key === "THIS_WEEK" ? { ...shelf, items: [next] } : shelf,
  );
  await stubLobby(page, { ...lobby, shelves }, [kafka]);
  await page.goto("/communities");
  await expect(
    page.getByRole("heading", { level: 1, name: title }),
  ).toBeVisible();
}

export const front = (page: Page) =>
  page.getByRole("heading", {
    level: 1,
    name: "12 sessions held, 2 communities, one memory",
  });

export const strandNames = (page: Page) =>
  page.getByRole("navigation", { name: "Communities by sessions held" });
