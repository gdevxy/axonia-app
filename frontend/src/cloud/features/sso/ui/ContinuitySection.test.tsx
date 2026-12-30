import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { ConnectionSuccession } from "@/cloud/features/sso/domain/connection-succession";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { linkPage } from "@/cloud/features/sso/domain/succession-link.test-helpers";
import { ContinuitySection } from "@/cloud/features/sso/ui/ContinuitySection";

const { close, declare, undo, links, permitted } = vi.hoisted(() => ({
  close: vi.fn(),
  declare: vi.fn(),
  undo: vi.fn(),
  links: vi.fn(),
  permitted: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: permitted, isLoading: false }),
}));

vi.mock("@/cloud/features/sso/api/use-succession", () => ({
  useDeclareSuccession: () => ({ mutate: declare, isPending: false }),
  useCloseSuccession: () => ({ mutate: close, isPending: false }),
  useUndoSuccessionLink: () => ({ mutate: undo, isPending: false }),
  useSuccessionLinks: () => links() as never,
}));

// The form needs another connection of the Organization to offer as a predecessor; with none it
// draws the sentence saying so instead, which would make the form's absence prove nothing.
vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: () =>
    ({
      data: [{ id: 7, displayName: "Acme Okta (old)", routedDomains: [] }],
      isPending: false,
    }) as never,
}));

// Noon UTC, deliberately: the suite pins TZ to America/Los_Angeles, so a midnight instant would
// render as the day before and the assertions below would be testing the fixture, not the format.
const OPEN: ConnectionSuccession = {
  predecessorConnectionId: 7,
  predecessorDisplayName: "Acme Okta (old)",
  closesAt: "2026-12-01T12:00:00Z",
  closedAt: null,
  open: true,
  rewrites: { "new.example": "old.example" },
  matchedCount: 412,
  matchesPurged: false,
};

const CLOSED: ConnectionSuccession = {
  predecessorConnectionId: null,
  predecessorDisplayName: null,
  closesAt: null,
  closedAt: "2026-10-12T12:00:00Z",
  open: false,
  rewrites: {},
  matchedCount: 412,
  matchesPurged: false,
};

/**
 * The state reached by doing nothing at all: the end date passes, `open` turns false, and the
 * declaration is still standing because nothing sweeps it. It is the likeliest end of any window
 * and the one the console has the most to get wrong.
 */
const LAPSED: ConnectionSuccession = {
  ...OPEN,
  // Dated in the past, unlike the open fixture it borrows from: a window lapses by its end arriving,
  // and a future date here would describe a state the backend cannot produce.
  closesAt: "2026-08-15T12:00:00Z",
  open: false,
};

function renderSection(connection: SsoConnection) {
  render(<ContinuitySection connection={connection} />);
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  permitted.mockReturnValue(true);
  links.mockReturnValue({
    data: linkPage([]),
    isPending: false,
    isError: false,
  });
  user = userEvent.setup({ delay: null });
});

describe("ContinuitySection", () => {
  describe("with no succession declared", () => {
    it("says what a succession is for, and offers the form", () => {
      renderSection(ssoConnection({ succession: null }));

      expect(
        screen.getByText(/used to arrive through another connection/i),
      ).toBeVisible();
      expect(
        screen.getByRole("button", { name: /predecessor/i }),
      ).toBeVisible();
    });

    // The case an administrator comes here looking for and does not find. Stated in the product
    // rather than only in the design doc, so the answer is where the question is asked.
    it("answers the change of provider that moved nobody's address", () => {
      renderSection(ssoConnection({ succession: null }));

      expect(
        screen.getByText(/Only needed where the email domains changed too/i),
      ).toBeVisible();
    });

    it("offers no form to an administrator who cannot write", () => {
      permitted.mockReturnValue(false);
      renderSection(ssoConnection({ succession: null }));

      expect(
        screen.queryByRole("button", { name: /predecessor/i }),
      ).not.toBeInTheDocument();
    });
  });

  describe("with one open", () => {
    it("names the predecessor and the end of the window", () => {
      renderSection(ssoConnection({ succession: OPEN }));

      expect(screen.getByText(/Acme Okta \(old\)/)).toBeVisible();
      expect(screen.getByText("Open until 1 December 2026.")).toBeVisible();
    });

    it("offers to close it, and asks before closing", async () => {
      renderSection(ssoConnection({ id: 3, succession: OPEN }));

      await user.click(screen.getByRole("button", { name: "Close now" }));

      expect(close).not.toHaveBeenCalled();
      expect(screen.getByRole("alertdialog")).toBeVisible();

      await user.click(screen.getByRole("button", { name: "Close" }));

      expect(close.mock.calls[0]?.[0]).toBe(3);
    });

    it("does not offer the form again while one is running", () => {
      renderSection(ssoConnection({ succession: OPEN }));

      expect(
        screen.queryByRole("button", { name: /predecessor/i }),
      ).not.toBeInTheDocument();
    });
  });

  // Nothing sweeps a lapsed window, so this is where most of them end up: `open` false, nobody
  // having closed anything, the predecessor still named and still undeletable because of it.
  describe("with one that lapsed on its own", () => {
    it("says it lapsed, never that somebody closed it", () => {
      renderSection(ssoConnection({ succession: LAPSED }));

      expect(screen.getByText("Lapsed on 15 August 2026.")).toBeVisible();
      expect(screen.queryByText(/^Closed/)).not.toBeInTheDocument();
    });

    // The declaration is what holds the predecessor undeletable, and its own refusal tells an
    // administrator to close the succession: a console that hides the button hides the remedy.
    it("still offers to close it, because the declaration still stands", async () => {
      renderSection(ssoConnection({ id: 3, succession: LAPSED }));

      await user.click(screen.getByRole("button", { name: "Close now" }));
      await user.click(screen.getByRole("button", { name: "Close" }));

      expect(close.mock.calls[0]?.[0]).toBe(3);
    });

    it("offers the form again, so a lapsed window can be re-declared", () => {
      renderSection(ssoConnection({ succession: LAPSED }));

      expect(
        screen.getByRole("button", { name: /predecessor/i }),
      ).toBeVisible();
    });
  });

  describe("with one closed", () => {
    it("says when it closed", () => {
      renderSection(ssoConnection({ succession: CLOSED }));

      expect(screen.getByText("Closed on 12 October 2026.")).toBeVisible();
    });

    it("offers no close, because there is no declaration left to close", () => {
      renderSection(ssoConnection({ succession: CLOSED }));

      expect(
        screen.queryByRole("button", { name: "Close now" }),
      ).not.toBeInTheDocument();
    });

    // A customer migrates twice. Without this the section is a dead end: the window is gone, the
    // form never comes back, and a second succession can only be declared through the API.
    it("offers the form again, so a second migration can be declared", () => {
      renderSection(ssoConnection({ succession: CLOSED }));

      expect(
        screen.getByRole("button", { name: /predecessor/i }),
      ).toBeVisible();
    });

    // A window whose predecessor is gone reads as closed, because that is what Keycloak was told,
    // and an administrator who never closed it is owed the reason.
    it("says so when the connection it succeeded is gone", () => {
      renderSection(
        ssoConnection({
          succession: {
            ...OPEN,
            predecessorDisplayName: null,
            open: false,
            closedAt: null,
          },
        }),
      );

      expect(screen.getByText(/Predecessor connection deleted/i)).toBeVisible();
      // Its end date can still be in the future: it stopped when the predecessor did.
      expect(screen.getByText("Stopped.")).toBeVisible();
      expect(screen.queryByText(/Lapsed on/)).not.toBeInTheDocument();
    });
  });

  // The two fields retention writes reach the match list through this section and nowhere else.
  // Hardcoding either of them at the call site compiles and passes every other test here, and the
  // purged panel - the state every long-lived succession ends in - becomes unreachable in the
  // product with nothing to say so.
  it("hands the match list what retention did to it", () => {
    renderSection(
      ssoConnection({
        succession: { ...CLOSED, matchedCount: 907, matchesPurged: true },
      }),
    );

    expect(screen.getByText("Matched members (907)")).toBeVisible();
    expect(screen.getByText(/no longer kept/i)).toBeVisible();
    expect(screen.queryByRole("searchbox")).not.toBeInTheDocument();
  });

  // A window the backend calls open always carries its end, but the field is nullable on the wire
  // and a missing date may not be printed as "Open until Invalid Date".
  it("still says it is open when no end date came back", () => {
    renderSection(ssoConnection({ succession: { ...OPEN, closesAt: null } }));

    expect(screen.getByText("Open.")).toBeVisible();
  });
});
