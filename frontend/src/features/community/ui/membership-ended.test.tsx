// The real API client under the real gate, with only the network stood in for: each of these shows
// its own error beside its button, and none may be left standing next to the ended screen.

import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactElement } from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { SuspendedOrganizationGate } from "@/auth/SuspendedOrganizationGate";
import { NoticeLine } from "@/components/ui/NoticeLine";
import { CommunityForm } from "@/features/community/ui/CommunityForm";
import { JoinAction } from "@/features/community/ui/JoinAction";
import { LobbyJoinButton } from "@/features/community/ui/lobby/LobbyJoinButton";
import { jsonResponse, urlOf } from "@/test/fetch";
import { inQueryClient } from "@/test/query-client";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn(), signoutRedirect: vi.fn() }),
}));

const READS = new Map<string, unknown>([
  ["/axonia/community-kinds", [{ id: 1, label: "Guild", communityCount: 0 }]],
  [
    "/axonia/organizations/current",
    { id: "acme", name: "Acme", kind: "ENTERPRISE" },
  ],
]);

function refuseEveryWrite() {
  return vi.spyOn(globalThis, "fetch").mockImplementation((input, init) => {
    const { pathname } = new URL(urlOf(input), window.location.origin);
    if ((init?.method ?? "GET") !== "GET") {
      return Promise.resolve(
        jsonResponse(
          {
            status: 403,
            detail: "This membership has ended.",
            code: "membership_ended",
          },
          403,
        ),
      );
    }
    const answer = READS.get(pathname);
    return Promise.resolve(
      jsonResponse(answer ?? {}, answer === undefined ? 404 : 200),
    );
  });
}

function show(ui: ReactElement) {
  render(
    <ThemeProvider>
      <MemoryRouter>
        <NoticeLine />
        <SuspendedOrganizationGate>{ui}</SuspendedOrganizationGate>
      </MemoryRouter>
    </ThemeProvider>,
    inQueryClient(),
  );
}

async function expectOnlyTheEndedScreen() {
  expect(
    await screen.findByRole("heading", { name: "This membership has ended" }),
  ).toBeInTheDocument();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
}

afterEach(() => {
  sessionStorage.clear();
  localStorage.clear();
  vi.restoreAllMocks();
});

describe("a membership that ended before the press", () => {
  it.each([
    ["a community's page", <JoinAction key="page" slug="platform" />],
    ["the lobby", <LobbyJoinButton key="lobby" slug="platform" />],
  ])("replaces the join on %s", async (_where, ui) => {
    // given
    const fetched = refuseEveryWrite();
    show(ui);

    // when
    await userEvent.click(screen.getByRole("button", { name: "Join" }));

    // then
    await expectOnlyTheEndedScreen();
    expect(fetched).toHaveBeenCalledOnce();
  });

  it("replaces the form that creates a community", async () => {
    // given
    refuseEveryWrite();
    const onCreated = vi.fn();
    show(<CommunityForm onCreated={onCreated} />);
    await userEvent.type(screen.getByLabelText(/name/i), "Platform");
    await userEvent.click(
      await screen.findByRole("button", { name: /choose a kind/i }),
    );
    await userEvent.click(screen.getByRole("option", { name: "Guild" }));

    // when
    await userEvent.click(screen.getByRole("button", { name: "Create" }));

    // then
    await expectOnlyTheEndedScreen();
    expect(onCreated).not.toHaveBeenCalled();
  });
});
