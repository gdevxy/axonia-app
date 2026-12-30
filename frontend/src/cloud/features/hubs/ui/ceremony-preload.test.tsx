import { render } from "@testing-library/react";
import type { ReactElement } from "react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { preloadHeroCeremony } from "@/features/community/ui/ceremony/lazy-ceremonies";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { DiscoverPage } from "./DiscoverPage";
import { HubPreviewPage } from "./HubPreviewPage";
import { InvitePage } from "./InvitePage";

const { pending, idle } = vi.hoisted(() => ({
  pending: { data: undefined, isPending: true, error: null },
  idle: { mutate: () => undefined, isPending: false },
}));

vi.mock("@/features/community/ui/ceremony/lazy-ceremonies", () => ({
  preloadHeroCeremony: vi.fn(),
}));
vi.mock("@/auth/session", () => ({
  useAuth: () => ({ isAuthenticated: true, signinRedirect: vi.fn() }),
}));
vi.mock("@/auth/enter-organization", () => ({ enterOrganization: vi.fn() }));
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => ({ data: [] }),
}));
vi.mock("../api/use-hub-directory", () => ({
  useHubDirectory: () => pending,
}));
vi.mock("../api/use-hub-preview", () => ({ useHubPreview: () => pending }));
vi.mock("../api/use-invites", () => ({
  useInvitePreview: () => pending,
  useAcceptInvite: () => idle,
}));
vi.mock("../api/use-join-hub", () => ({ useJoinHub: () => idle }));
vi.mock("./LobbyTopbar", () => ({ LobbyTopbar: () => null }));
vi.mock("./CreateHubDialog", () => ({ CreateHubDialog: () => null }));

function renderPage(page: ReactElement) {
  return render(
    <ThemeProvider>
      <MemoryRouter>{page}</MemoryRouter>
    </ThemeProvider>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe("hub entry points that hand off a welcome", () => {
  it("load the welcome ahead from the directory", () => {
    // when
    renderPage(<DiscoverPage />);

    // then
    expect(preloadHeroCeremony).toHaveBeenCalled();
  });

  it("load the welcome ahead from a hub's shareable link", () => {
    // when
    renderPage(<HubPreviewPage address="rust" />);

    // then
    expect(preloadHeroCeremony).toHaveBeenCalled();
  });

  it("load the welcome ahead from an invitation", () => {
    // when
    renderPage(<InvitePage code="abc" />);

    // then
    expect(preloadHeroCeremony).toHaveBeenCalled();
  });
});
