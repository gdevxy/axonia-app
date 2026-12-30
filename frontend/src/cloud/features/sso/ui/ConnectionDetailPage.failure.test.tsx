import { render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ConnectionDetailPage } from "@/cloud/features/sso/ui/ConnectionDetailPage";

// Hoisted, because every factory below is: the page mounts the real step components, so each
// hook they reach for has to answer with something inert rather than with a network call.
const { mutationStub, queryStub, claimsQuery, can } = vi.hoisted(() => ({
  mutationStub: () => ({ mutate: () => undefined, isPending: false }),
  queryStub: () => ({ data: undefined, isPending: false }),
  claimsQuery: vi.fn(),
  can: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useSsoConnection: vi.fn(),
  useRefreshSsoConnection: () => ({
    refresh: () => undefined,
    isRefreshing: false,
  }),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can, isLoading: false }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCreateSsoConnection: mutationStub,
  useUpdateSsoConnection: mutationStub,
  useDeleteSsoConnection: mutationStub,
  useVerifySsoConnection: mutationStub,
  useCheckGraphConsent: mutationStub,
  useCheckIssuer: mutationStub,
  useUpdateConnectionDetails: mutationStub,
  useParseSamlMetadata: mutationStub,
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: queryStub,
  useSpMetadata: queryStub,
}));

vi.mock("@/cloud/features/sso/api/use-email-domain-claims", () => ({
  useEmailDomainClaims: claimsQuery,
  useClaimEmailDomain: mutationStub,
  useVerifyEmailDomain: mutationStub,
  useRevokeEmailDomainClaim: mutationStub,
}));

vi.mock("@/cloud/features/sso/api/use-verify-domain-via-directory", () => ({
  useVerifyDomainViaDirectory: mutationStub,
}));

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: mutationStub,
}));

const INDEX_PATH = "/settings/organization/login-methods";
const PATH = `${INDEX_PATH}/:connectionId`;
const INDEX_MARKER = "The connection list";

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path={PATH} element={<ConnectionDetailPage />} />
        <Route path={INDEX_PATH} element={<p>{INDEX_MARKER}</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

function renderDetail(connection: SsoConnection) {
  vi.mocked(useSsoConnection).mockReturnValue({
    data: connection,
    isPending: false,
    isError: false,
  } as never);
  renderAt(`${INDEX_PATH}/1`);
}

beforeEach(() => {
  vi.clearAllMocks();
  claimsQuery.mockReturnValue({ data: [], isPending: false });
  can.mockReturnValue(true);
});

/**
 * What the page says when a connection is not reachable: which failure, where to resume, and the
 * reason spelled out rather than left to a two-word chip.
 */
describe("ConnectionDetailPage, on a connection that is not reachable", () => {
  it("names the real failure and offers the way back in", () => {
    renderDetail(
      ssoConnection({
        readiness: "NOT_REACHABLE",
        lastTestOutcome: "FAILED",
        lastTestDetail: "ACCESS_DENIED",
      }),
    );

    const notice = within(screen.getByRole("alert"));
    expect(
      notice.getByText(
        "Somebody declined the sign-in at the provider, or the provider refused it.",
      ),
    ).toBeVisible();
    expect(
      notice.getByRole("button", { name: /resume at test sign-in/i }),
    ).toBeVisible();
  });

  // The reason `resumeStepId` exists: the failing step is the one to go back to, not the last one
  // in the order, and not the one whose failure the readiness chip happens to describe.
  it("offers the way back in at the step that actually failed", () => {
    renderDetail(
      ssoConnection({
        readiness: "NOT_REACHABLE",
        issuerReachable: false,
        lastTestOutcome: null,
      }),
    );

    const notice = within(screen.getByRole("alert"));
    expect(
      notice.getByRole("button", { name: /resume at credentials/i }),
    ).toBeVisible();
    expect(
      notice.getByText(/nothing usable answered at this issuer/i),
    ).toBeVisible();
  });

  // The ordinary case an earlier draft reported nothing for: an OIDC administrator never
  // acknowledged the callback, ran the test from the rail anyway, and it failed. The walk is at
  // Connect, so a notice tied to where the walk is would have left a two-word chip as the only
  // trace of the failure on the whole page.
  it("names a failure the walk's own position does not point at", () => {
    renderDetail(
      ssoConnection({
        readiness: "NOT_REACHABLE",
        callbackHandedOver: false,
        lastTestOutcome: "FAILED",
        lastTestDetail: "ACCESS_DENIED",
      }),
    );

    expect(screen.getByRole("heading", { name: "Connect" })).toBeVisible();
    const notice = within(screen.getByRole("alert"));
    expect(
      notice.getByText(
        "Somebody declined the sign-in at the provider, or the provider refused it.",
      ),
    ).toBeVisible();
    expect(
      notice.getByRole("button", { name: /resume at test sign-in/i }),
    ).toBeVisible();
  });

  // The rail marks no position when the domain model names none, and neither may the body: a step
  // card under a rail that agrees with nothing is a position invented by the page.
  it("opens on no step at all when the walk has no position", () => {
    renderDetail(ssoConnection({ readiness: "NOT_REACHABLE" }));

    expect(screen.getByText(/every step is done/i)).toBeVisible();
    expect(
      screen.queryByRole("heading", { name: "Provider" }),
    ).not.toBeInTheDocument();
  });

  // A connection that was live and stopped being live is the case this whole design is for: the
  // walk comes back, rather than the summary quietly showing a section whose fact now fails.
  it("pulls the walk back when a live connection regresses", () => {
    renderDetail(ssoConnection({ readiness: "LIVE", issuerReachable: false }));

    expect(
      screen.queryByRole("navigation", { name: /sections/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /resume at credentials/i }),
    ).toBeVisible();
  });

  // What the summary is made of has its own file; what this one owns is that the page chose it.
  it("graduates into the sections rather than into a step card", () => {
    renderDetail(ssoConnection());

    // Provider is the section a return visit opens on, and a section carries no footer action.
    expect(screen.getByRole("heading", { name: "Provider" })).toBeVisible();
    expect(
      screen.queryByRole("button", { name: "Continue" }),
    ).not.toBeInTheDocument();
  });

  /**
   * The index says why under the same chip. The page with the most room to say it was the one
   * saying least, so "Not reachable" stood alone on the screen an administrator opens to find out
   * what went wrong.
   */
  it("says why beneath the chip, not only on the index", () => {
    renderDetail(
      ssoConnection({
        readiness: "NOT_REACHABLE",
        lastTestOutcome: "FAILED",
        lastTestDetail: "ACCESS_DENIED",
      }),
    );

    expect(screen.getByText("Not reachable")).toBeVisible();
    // Twice over: the failure notice above the rail names the same reason, from the same sentence.
    expect(
      screen.getAllByText(
        "Somebody declined the sign-in at the provider, or the provider refused it.",
      ).length,
    ).toBeGreaterThan(0);
  });

  // The same readiness, and not the same news: an untested connection had a red chip claiming a
  // failure nobody had measured, over a sentence saying no test had run.
  it("names a never-tested connection untested, with no failure sentence under it", () => {
    renderDetail(
      ssoConnection({
        readiness: "NOT_REACHABLE",
        lastTestOutcome: null,
        lastTestAt: null,
      }),
    );

    expect(screen.getAllByText("Not tested yet").length).toBeGreaterThan(0);
    expect(screen.queryByText("Not reachable")).not.toBeInTheDocument();
    expect(screen.queryByText("Not tested yet.")).not.toBeInTheDocument();
  });
});
