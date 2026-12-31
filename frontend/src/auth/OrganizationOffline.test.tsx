import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { OrganizationOffline } from "@/auth/OrganizationOffline";
import type { OrganizationOfflineReason } from "@/auth/token";
import { EditionProvider } from "@/edition-context";
import { openSlots } from "@/open-slots";
import { ThemeProvider } from "@/theme/ThemeProvider";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

const signinRedirect = vi.fn();
const signoutRedirect = vi.fn();
const onRetry = vi.fn();

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect, signoutRedirect }),
}));

afterEach(() => {
  window.localStorage.clear();
  window.sessionStorage.clear();
  vi.clearAllMocks();
});

function renderOffline(reason: OrganizationOfflineReason = "SUSPENDED") {
  return render(
    <ThemeProvider>
      <OrganizationOffline reason={reason} onRetry={onRetry} />
    </ThemeProvider>,
  );
}

describe("OrganizationOffline, suspended", () => {
  it("names the state and offers a way out", async () => {
    window.localStorage.setItem("axonia.active-organization", "acme");

    renderOffline();

    expect(
      screen.getByRole("heading", { name: /account is suspended/i }),
    ).toBeInTheDocument();

    await user.click(
      screen.getByRole("button", { name: /choose another organization/i }),
    );

    expect(
      window.localStorage.getItem("axonia.active-organization"),
    ).toBeNull();
    expect(window.sessionStorage.getItem("axonia.auto-enter-attempted")).toBe(
      "1",
    );
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email",
      state: { returnTo: "/" },
    });
  });

  it("puts trying again first, because the state is recoverable", () => {
    renderOffline();

    expect(screen.getByRole("button", { name: "Try again" })).toHaveClass(
      "bg-primary",
    );
    expect(
      screen.getByRole("button", { name: /choose another organization/i }),
    ).not.toHaveClass("bg-primary");
  });

  it("signs out through the app's real logout, not the 401 plumbing", async () => {
    window.localStorage.setItem("axonia.active-organization", "acme");

    renderOffline();

    await user.click(screen.getByRole("button", { name: /sign out/i }));

    expect(
      window.localStorage.getItem("axonia.active-organization"),
    ).toBeNull();
    expect(signoutRedirect).toHaveBeenCalled();
  });

  it("offers a retry, because an unsuspend tells no open tab about itself", async () => {
    renderOffline();

    await user.click(screen.getByRole("button", { name: /try again/i }));

    expect(onRetry).toHaveBeenCalledTimes(1);
  });
});

describe("OrganizationOffline, closed", () => {
  it("says the account is closed, without promising it is temporary", () => {
    renderOffline("CLOSED");

    expect(
      screen.getByRole("heading", { name: /account is closed/i }),
    ).toBeInTheDocument();
    expect(screen.getByText(/permanent/i)).toBeInTheDocument();
    expect(screen.queryByText(/temporarily offline/i)).not.toBeInTheDocument();
    expect(
      screen.queryByText(/contact your administrator/i),
    ).not.toBeInTheDocument();
  });

  it("offers no retry, because there is nothing to wait for", () => {
    renderOffline("CLOSED");

    expect(
      screen.queryByRole("button", { name: /try again/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /choose another organization/i }),
    ).toBeInTheDocument();
  });

  it("puts another organization first, because the state is terminal", () => {
    renderOffline("CLOSED");

    expect(
      screen.getByRole("button", { name: /choose another organization/i }),
    ).toHaveClass("bg-primary");
  });
});

describe("OrganizationOffline, membership ended", () => {
  it("says so calmly and leads to the lobby without entering another organization", async () => {
    // given
    window.localStorage.setItem("axonia.active-organization", "acme");
    const { container } = renderOffline("ENDED");

    // when
    await user.click(
      screen.getByRole("button", { name: "Discover communities" }),
    );

    // then
    expect(
      screen.getByRole("heading", { name: "This membership has ended" }),
    ).toBeInTheDocument();
    expect(container.querySelector("[class*=danger]")).toBeNull();
    expect(
      window.localStorage.getItem("axonia.active-organization"),
    ).toBeNull();
    expect(window.sessionStorage.getItem("axonia.auto-enter-attempted")).toBe(
      "1",
    );
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email",
      state: { returnTo: "/" },
    });
  });

  it("offers no retry, because access does not come back by waiting", () => {
    renderOffline("ENDED");

    expect(
      screen.queryByRole("button", { name: /try again/i }),
    ).not.toBeInTheDocument();
  });

  it("leads nowhere else in an installation, which has one organization", () => {
    render(
      <EditionProvider
        edition={{ ...openSlots, organizationScope: "installation" }}
      >
        <ThemeProvider>
          <OrganizationOffline reason="ENDED" onRetry={onRetry} />
        </ThemeProvider>
      </EditionProvider>,
    );

    expect(
      screen.queryByRole("button", { name: "Discover communities" }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Sign out" }),
    ).toBeInTheDocument();
  });
});
