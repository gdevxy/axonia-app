import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactElement } from "react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { renderInEdition } from "@/cloud/edition.test-helpers";
import { PersonHoverCard } from "@/components/patterns/PersonHoverCard";
import type { Membership } from "@/features/community/domain/membership";
import { MemberRow } from "@/features/community/ui/MemberRow";
import { useMe } from "@/features/identity/api/use-me";
import type { User } from "@/features/identity/domain/user";
import { AccountHero } from "@/features/identity/ui/AccountHero";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { ringKeys } from "../api/query-keys";
import type { Ring } from "../domain/ring";

vi.mock("../adapters/http-ring-gateway", () => ({
  httpRingGateway: { resolveRings: vi.fn(() => Promise.resolve([])) },
}));
vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { preferred_username: "alice", sub: "sub-1" } },
    signoutRedirect: vi.fn(),
  }),
}));
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: vi.fn(() => ({ data: undefined })),
}));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => ({ data: undefined }),
}));

function renderRinged(
  ui: ReactElement,
  rings: Readonly<Record<string, Ring>> = {},
) {
  const client = new QueryClient();
  for (const [subject, ring] of Object.entries(rings)) {
    client.setQueryData(ringKeys.worn(subject), ring);
  }
  return renderInEdition(
    <ThemeProvider>
      <QueryClientProvider client={client}>
        <MemoryRouter>{ui}</MemoryRouter>
      </QueryClientProvider>
    </ThemeProvider>,
  );
}

const bob: User = {
  id: "bob",
  displayName: "Bob Lee",
  memberStatus: "PRESENT",
  avatarIsOwn: false,
  timeZoneIsOwn: false,
};

const member: Membership = {
  id: 2,
  communityId: 1,
  userId: "bob",
  role: "MEMBER",
  joinedAt: "2026-04-02T00:00:00Z",
  updatedAt: "2026-04-02T00:00:00Z",
};

function row(user: User) {
  return (
    <ul>
      <MemberRow
        member={member}
        user={user}
        isYou={false}
        isDisabled={false}
        onChangeRole={vi.fn()}
      />
    </ul>
  );
}

describe("the avatar ring on the surfaces that draw people", () => {
  it("wears the ring the member directory resolved", () => {
    renderRinged(row(bob), { bob: "EMBER" });

    expect(screen.getByTestId("avatar-ring")).toHaveAttribute(
      "data-ring",
      "EMBER",
    );
  });

  it("draws no ring around a member who wears none", () => {
    renderRinged(row(bob));

    expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument();
  });

  it("draws no ring around a presenter who wears none", () => {
    renderRinged(<PersonHoverCard name="Bob Lee" user={bob} />);

    expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument();
  });

  it("rings a presenter on the stack and on the card alike", () => {
    renderRinged(<PersonHoverCard name="Bob Lee" user={bob} />, {
      bob: "TEAL",
    });

    const rings = screen.getAllByTestId("avatar-ring");
    expect(rings).toHaveLength(2);
    expect(rings[0]).toHaveAttribute("data-ring", "TEAL");
  });

  it("wears the ring the profile's subject wears, on the account hero", () => {
    renderRinged(
      <AccountHero
        user={bob}
        organizationCount={2}
        expertiseCount={5}
        onChangePicture={vi.fn()}
      />,
      { bob: "VIOLET" },
    );

    expect(screen.getByTestId("avatar-ring")).toHaveAttribute(
      "data-ring",
      "VIOLET",
    );
  });

  // The ring is drawn over the avatar, so it must not swallow the control over it.
  it("leaves the change-picture control reachable through the ring", async () => {
    const user = userEvent.setup({ delay: null });
    const onChangePicture = vi.fn();
    renderRinged(
      <AccountHero
        user={bob}
        organizationCount={2}
        expertiseCount={5}
        onChangePicture={onChangePicture}
      />,
      { bob: "VIOLET" },
    );

    await user.click(screen.getByRole("button", { name: "Change picture" }));

    expect(onChangePicture).toHaveBeenCalled();
  });

  // jsdom draws no paint, so what it can pin is the box: the ring fills a positioned box that
  // follows the avatar's corners, on every decorated avatar a surface draws.
  it("draws every ring inside a positioned box that follows the avatar's corners", () => {
    renderRinged(
      <>
        {row(bob)}
        <PersonHoverCard name="Bob Lee" user={bob} />
      </>,
      { bob: "EMBER" },
    );

    const rings = screen.getAllByTestId("avatar-ring");
    expect(rings).toHaveLength(3);
    for (const ring of rings) {
      expect(ring.parentElement).toHaveClass(
        "relative",
        "inline-flex",
        "rounded-full",
      );
    }
  });

  it("wears the caller's ring in the top bar and in the menu's identity card", async () => {
    const user = userEvent.setup({ delay: null });
    vi.mocked(useMe).mockReturnValue({
      data: { ...bob, id: "sub-1", displayName: "Alice Anderson" },
    } as never);
    renderRinged(<AccountMenu />, { "sub-1": "FERN" });

    expect(screen.getByTestId("avatar-ring")).toHaveAttribute(
      "data-ring",
      "FERN",
    );

    await user.click(screen.getByRole("button", { name: "Account" }));

    await waitFor(() =>
      expect(screen.getAllByTestId("avatar-ring")).toHaveLength(2),
    );
  });
});
