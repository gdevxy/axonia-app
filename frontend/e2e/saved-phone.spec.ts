import { expect, test } from "@playwright/test";

import { E2E_USER_ID } from "./api";
import { shellOfCommunity, SLUG, stubReads } from "./community-home";
import { overflowing } from "./overflow";

test.use({
  viewport: { width: 412, height: 892 },
  isMobile: true,
  hasTouch: true,
});

const contributor = {
  id: E2E_USER_ID,
  displayName: "Alexander D. (Lex)",
  email: "dev@example.test",
  memberStatus: "PRESENT",
  avatarIsOwn: false,
};

const artifact = {
  id: 31,
  communityId: 1,
  typeId: 1,
  type: "ADR",
  title: "I'd like to know more about Spring Boot",
  description: "",
  url: "https://example.com/spring",
  tags: ["spring"],
  contributorUserId: E2E_USER_ID,
  loveCount: 0,
  provenance: {
    sessionId: 4,
    segmentId: 8,
    label: "I'd like to know more about Spring Boot",
    seriesTitle: "Monthly Backend Guild",
    heldOn: "2026-08-28",
  },
  status: "ACTIVE",
  createdAt: "2026-08-28T10:00:00Z",
  updatedAt: "2026-08-28T10:00:00Z",
};

const LONG_COMMUNITY =
  "Distributed Systems and Platform Reliability Engineering Practitioners";

test("the saved items fit a phone, however long a community's name", async ({
  page: browser,
}) => {
  // given
  const community = {
    id: 1,
    slug: SLUG,
    name: LONG_COMMUNITY,
    accentColor: null,
  };
  const savedAt = "2026-08-29T10:00:00Z";
  await stubReads(browser, {
    ...shellOfCommunity,
    "/axonia/artifact-types": [],
    "/axonia/users/resolve": [contributor],
    "/axonia/me/saved": [
      { kind: "artifact", artifact, community, savedAt, helped: null },
      {
        kind: "session",
        session: {
          id: 4,
          communityId: 1,
          title: "Monthly Backend Guild",
          status: "HELD",
          scheduledAt: "2026-08-28T10:00:00Z",
          occurrenceDate: null,
          facilitatorUserId: E2E_USER_ID,
          slotCount: 2,
          recordingUrl: null,
        },
        community,
        savedAt,
      },
    ],
  });

  // when
  await browser.goto("/me/saved");

  // then
  await expect(browser.getByRole("link", { name: LONG_COMMUNITY })).toHaveCount(
    2,
  );
  expect(await overflowing(browser)).toEqual([]);
});
