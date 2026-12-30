import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {
  afterAll,
  beforeAll,
  beforeEach,
  describe,
  expect,
  it,
  vi,
} from "vitest";

import type { ConnectionSuccession } from "@/cloud/features/sso/domain/connection-succession";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ContinuitySection } from "@/cloud/features/sso/ui/ContinuitySection";

// Split out of ContinuitySection.test.tsx, which crossed the 300-line cap: everything about what
// the close confirmation says, which is the one sentence on this section that changes with the
// connection rather than with the window.

const { close, links, permitted } = vi.hoisted(() => ({
  close: vi.fn(),
  links: vi.fn(),
  permitted: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: permitted, isLoading: false }),
}));

vi.mock("@/cloud/features/sso/api/use-succession", () => ({
  useDeclareSuccession: () => ({ mutate: vi.fn(), isPending: false }),
  useCloseSuccession: () => ({ mutate: close, isPending: false }),
  useUndoSuccessionLink: () => ({ mutate: vi.fn(), isPending: false }),
  useSuccessionLinks: () => links() as never,
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: () => ({ data: [], isPending: false }) as never,
}));

const OPEN: ConnectionSuccession = {
  predecessorConnectionId: 7,
  predecessorDisplayName: "Acme Okta (old)",
  closesAt: "2026-12-01T12:00:00Z",
  closedAt: null,
  open: true,
  rewrites: {},
  matchedCount: 412,
  matchesPurged: false,
};

/**
 * A window an administrator ended, which keeps the end it was given: closing nulls the predecessor
 * and stamps `closedAt`, and `closesAt` stays as the record of when the residual below stops.
 *
 * Dated relative to now rather than pinned, because what is asserted is whether the residual is
 * still running, and a fixed date would start reading as the other case the moment it passed.
 */
function closedWindowEnding(closesAt: Date): ConnectionSuccession {
  return {
    predecessorConnectionId: null,
    predecessorDisplayName: null,
    closesAt: closesAt.toISOString(),
    closedAt: "2026-10-12T12:00:00Z",
    open: false,
    rewrites: {},
    matchedCount: 412,
    matchesPurged: false,
  };
}

function daysFromNow(days: number): Date {
  return new Date(Date.now() + days * 24 * 60 * 60 * 1000);
}

function renderSection(connection: SsoConnection) {
  render(<ContinuitySection connection={connection} />);
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  permitted.mockReturnValue(true);
  links.mockReturnValue({ data: [], isPending: false, isError: false });
  user = userEvent.setup({ delay: null });
});

async function openTheDialog(connection: SsoConnection) {
  renderSection(connection);
  await user.click(screen.getByRole("button", { name: "Close now" }));
  return within(screen.getByRole("alertdialog"));
}

describe("the close confirmation", () => {
  // `SuccessionService.close` re-provisions the providers of the domains this connection routes and
  // no others, so an alias whose domain has stopped routing keeps matching until the window's
  // original end. Closing is not absolute, and the dialog is where that has to be said.
  it("says what closing cannot reach, on a connection with a lapsed domain", async () => {
    const dialog = await openTheDialog(
      ssoConnection({
        emailDomains: ["new.example", "stopped.example"],
        routedDomains: ["new.example"],
        succession: OPEN,
      }),
    );

    expect(dialog.getByText(/Address matching stops now/)).toBeVisible();
    expect(
      dialog.getByText(/goes on matching until 1 December 2026/),
    ).toBeVisible();
  });

  // The common case really does stop everything, and hedging it everywhere would leave every
  // administrator less sure than the facts warrant.
  it("says only that it stops, where every domain is routing", async () => {
    const dialog = await openTheDialog(ssoConnection({ succession: OPEN }));

    expect(dialog.getByText(/Address matching stops now/)).toBeVisible();
    expect(
      dialog.queryByText(/goes on matching until/),
    ).not.toBeInTheDocument();
  });

  // A declared domain is whatever an administrator typed, stored verbatim; a routed one is
  // normalised by the backend. Compared raw, a perfectly healthy connection is reported as having a
  // lapsed domain, in the very dialog this sentence exists to make truthful.
  it("reads a capitalised declared domain as the domain it routes", async () => {
    const dialog = await openTheDialog(
      ssoConnection({
        emailDomains: ["Acme.Example", " second.example"],
        routedDomains: ["acme.example", "second.example"],
        succession: OPEN,
      }),
    );

    expect(
      dialog.queryByText(/goes on matching until/),
    ).not.toBeInTheDocument();
  });
});

/**
 * The one state in which the row, the provider and the console genuinely disagree, and the only one
 * an administrator cannot otherwise find out about: the connection's health check asserts over the
 * same routes the close wrote, so it reports nothing.
 */
describe("after the close", () => {
  it("still names what the close could not reach", () => {
    renderSection(
      ssoConnection({
        emailDomains: ["new.example", "stopped.example"],
        routedDomains: ["new.example"],
        succession: closedWindowEnding(daysFromNow(30)),
      }),
    );

    expect(screen.getByText(/^Closed on /)).toBeVisible();
    expect(screen.getByText(/goes on matching until/)).toBeVisible();
  });

  // Once that end passes the authenticator fails closed on its own, and the sentence would be
  // naming a date in the past as though something still depended on it.
  it("says nothing about it once the original end has passed", () => {
    renderSection(
      ssoConnection({
        emailDomains: ["new.example", "stopped.example"],
        routedDomains: ["new.example"],
        succession: closedWindowEnding(daysFromNow(-1)),
      }),
    );

    expect(
      screen.queryByText(/goes on matching until/),
    ).not.toBeInTheDocument();
  });

  it("says nothing about it where every domain is routing", () => {
    renderSection(
      ssoConnection({
        emailDomains: ["new.example"],
        routedDomains: ["new.example"],
        succession: closedWindowEnding(daysFromNow(30)),
      }),
    );

    expect(
      screen.queryByText(/goes on matching until/),
    ).not.toBeInTheDocument();
  });
});

/**
 * The window's end is a day an administrator picked, written as the last instant of that day in UTC,
 * and the card has to read it back in UTC too. Driven from a zone east of UTC because that is the
 * only place the mistake shows: the suite is pinned to `America/Los_Angeles`, where 23:59:59Z is
 * still the same afternoon. `succession-window.test.ts` owns the rule; this pins that the card uses
 * it rather than formatting in whatever zone the reader happens to be in.
 */
describe("read east of UTC", () => {
  const pinned = process.env.TZ;

  beforeAll(() => {
    process.env.TZ = "Europe/Zurich";
  });

  afterAll(() => {
    process.env.TZ = pinned;
  });

  it("names the day that was picked, not the one after it", () => {
    renderSection(
      ssoConnection({
        succession: { ...OPEN, closesAt: "2026-12-01T23:59:59Z" },
      }),
    );

    expect(screen.getByText(/^Open until 1 December 2026\./)).toBeVisible();
  });
});
