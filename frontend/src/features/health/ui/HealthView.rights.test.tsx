import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useContributionPolicyQuery } from "@/features/community/api/use-contribution-policy";
import { useMyMembership } from "@/features/community/api/use-membership";
import { curated } from "@/features/community/domain/contribution-policy";
import { useOpenWork } from "@/features/health/api/use-open-work";
import type { OpenWork } from "@/features/health/domain/help";
import {
  snapshotFixture,
  troubledSnapshotFixture,
} from "@/features/health/domain/snapshot-fixture";
import { HealthView } from "@/features/health/ui/HealthView";
import { mockLoaded } from "@/test/health-view";

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: () => true, isLoading: false }),
}));
vi.mock("@/features/community/api/use-management-policy", () => ({
  useManagementPolicyQuery: () => ({ data: undefined, isLoading: false }),
}));
vi.mock("@/features/community/api/use-contribution-policy", () => ({
  useContributionPolicyQuery: vi.fn(),
}));
vi.mock("@/features/community/api/use-membership", () => ({
  useMyMembership: vi.fn(),
}));
vi.mock("@/features/health/api/use-health", () => ({
  useHealthSnapshot: vi.fn(),
}));
vi.mock("@/features/health/api/use-open-work", () => ({
  useOpenWork: vi.fn(),
}));

const UNCLOSED: OpenWork = {
  upcoming: { id: 7, at: "2026-12-04T17:00:00Z", freePlaces: 2 },
  unclosed: [{ id: 5, at: "2026-10-28T17:00:00Z" }],
  withoutResources: [{ id: 4, at: "2026-09-26T17:00:00Z" }],
};
const NOTHING_AHEAD: OpenWork = {
  upcoming: null,
  unclosed: [],
  withoutResources: [],
};

function renderFor(
  role: "ORGANIZER" | "MEMBER" | null,
  { canStartSeries = false, dormant = false } = {},
) {
  vi.mocked(useMyMembership).mockReturnValue({
    data: role === null ? null : { role },
    isLoading: false,
  } as never);
  vi.mocked(useContributionPolicyQuery).mockReturnValue({
    data: { ...curated(), canStartSeries },
    isLoading: false,
  } as never);
  const snapshot = dormant ? troubledSnapshotFixture() : snapshotFixture();
  snapshot.cadence = {
    ...snapshot.cadence,
    nextSessionAt: null,
    ...(dormant && { rhythm: "DORMANT" as const }),
  };
  mockLoaded(snapshot);
  render(
    <MemoryRouter>
      <HealthView slug="ring" />
    </MemoryRouter>,
  );
}

const actions = () =>
  screen.queryAllByRole("link").map((link) => link.textContent);

beforeEach(() => vi.mocked(useOpenWork).mockReturnValue(UNCLOSED));

describe("what a reader may do about the health of a community", () => {
  it("lets an organizer close a session", () => {
    // when
    renderFor("ORGANIZER");

    // then
    expect(actions()).toEqual([
      "Fill a free place",
      "Close 28 Oct",
      "Add to 26 Sep",
    ]);
  });

  it("tells a plain member of an unclosed session without offering to close it", () => {
    // when
    renderFor("MEMBER", { canStartSeries: true });

    // then
    expect(actions()).toEqual(["Fill a free place", "Add to 26 Sep"]);
    expect(
      screen.getByText("1 past session is not closed yet."),
    ).toBeInTheDocument();
  });

  it.each([
    { canStartSeries: true, offered: ["Ask for a talk", "Schedule a session"] },
    { canStartSeries: false, offered: ["Ask for a talk"] },
  ])(
    "offers a member $offered when starting a series is $canStartSeries",
    ({ canStartSeries, offered }) => {
      // given
      vi.mocked(useOpenWork).mockReturnValue(NOTHING_AHEAD);

      // when
      renderFor("MEMBER", { canStartSeries });

      // then
      expect(actions()).toEqual(offered);
      expect(screen.getByText(/^Nothing is ahead\./)).toBeInTheDocument();
    },
  );

  it.each([
    { role: "ORGANIZER" as const, canStartSeries: false, links: 1 },
    { role: "MEMBER" as const, canStartSeries: true, links: 1 },
    { role: "MEMBER" as const, canStartSeries: false, links: 0 },
    { role: null, canStartSeries: true, links: 0 },
  ])(
    "gives a dormant community's $role $links next move, series $canStartSeries",
    ({ role, canStartSeries, links }) => {
      // when
      renderFor(role, { canStartSeries, dormant: true });

      // then
      expect(actions()).toHaveLength(links);
    },
  );

  it("states the facts to a reader who never joined, and offers nothing", () => {
    // when
    renderFor(null, { canStartSeries: true });

    // then
    expect(actions()).toEqual([]);
    expect(
      screen.getByText("1 past session is not closed yet."),
    ).toBeInTheDocument();
  });
});
