import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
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
const TENANT = "11111111-2222-3333-4444-555555555555";

function pageAt(path: string) {
  return (
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path={PATH} element={<ConnectionDetailPage />} />
        <Route path={INDEX_PATH} element={<p>{INDEX_MARKER}</p>} />
      </Routes>
    </MemoryRouter>
  );
}

function answerWith(connection: SsoConnection) {
  vi.mocked(useSsoConnection).mockReturnValue({
    data: connection,
    isPending: false,
    isError: false,
  } as never);
}

function renderAt(path: string) {
  return render(pageAt(path));
}

function renderDetail(connection: SsoConnection) {
  answerWith(connection);
  return renderAt(`${INDEX_PATH}/1`);
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  claimsQuery.mockReturnValue({ data: [], isPending: false });
  can.mockReturnValue(true);
  user = userEvent.setup({ delay: null });
});

describe("ConnectionDetailPage", () => {
  it("walks an incomplete connection", () => {
    renderDetail(
      ssoConnection({ readiness: "NOT_REACHABLE", lastTestOutcome: null }),
    );

    expect(screen.getByRole("button", { name: /provider/i })).toBeVisible();
    expect(
      screen.queryByRole("tablist", { name: /sections/i }),
    ).not.toBeInTheDocument();
  });

  it("opens the walk at the step the domain model says it is on", () => {
    renderDetail(
      ssoConnection({
        readiness: "NOT_REACHABLE",
        lastTestOutcome: null,
        lastTestAt: null,
      }),
    );

    expect(screen.getByRole("heading", { name: "Connect" })).toBeVisible();
  });

  /**
   * The reported defect, end to end. A SAML connection created from an Entra application ID has
   * its metadata before anybody has touched the enterprise application, and the walk used to read
   * that as a finished handover and open on its last step: two green ticks over a page header
   * reading "Not tested yet", on a connection where every piece of human work was outstanding.
   */
  it("opens a freshly created Entra SAML connection on Connect, not on the test", () => {
    renderDetail(
      ssoConnection({
        protocol: "SAML",
        provider: "ENTRA",
        readiness: "NOT_REACHABLE",
        callbackHandedOver: true,
        lastTestOutcome: null,
        lastTestAt: null,
        emailDomains: [],
        routedDomains: [],
      }),
    );

    expect(screen.getByRole("heading", { name: "Connect" })).toBeVisible();
    expect(
      screen.queryByRole("heading", { name: "Test sign-in" }),
    ).not.toBeInTheDocument();
  });

  it("retreats a step without leaving the walk", async () => {
    renderDetail(
      ssoConnection({ readiness: "NOT_REACHABLE", lastTestOutcome: null }),
    );

    await user.click(screen.getByRole("button", { name: "Back" }));

    expect(screen.getByRole("heading", { name: "Credentials" })).toBeVisible();
  });

  // Finish sits on the last step and opens only once the test passed and a domain routes. A
  // failed test holds it shut: nothing after Test sign-in is left to walk into, so the footer's one
  // job is to refuse to finish a connection that signs nobody in.
  it("holds Finish shut on a sign-in test that failed", async () => {
    renderDetail(
      ssoConnection({
        readiness: "NOT_REACHABLE",
        lastTestOutcome: "FAILED",
        routedDomains: [],
      }),
    );

    await user.click(
      screen.getByRole("button", { name: "Resume at Test sign-in" }),
    );

    expect(screen.getByRole("button", { name: "Finish" })).toBeDisabled();
  });

  // The walk's last step has somewhere to finish to, and it is the list the connection came from.
  // A connection whose every fact is proved graduates on its own, so the one walk that still
  // offers Finish open is a regression: the issuer check failed after the test passed and a domain
  // routed, the walk resumes at Credentials, and Test sign-in is reached from the rail.
  it("returns to the list when the last step is finished", async () => {
    renderDetail(
      ssoConnection({
        readiness: "LIVE",
        issuerReachable: false,
        lastTestOutcome: "PASSED",
      }),
    );

    await user.click(screen.getByRole("button", { name: /test sign-in/i }));
    await user.click(screen.getByRole("button", { name: "Finish" }));

    expect(screen.getByText(INDEX_MARKER)).toBeVisible();
  });

  it("graduates a live connection into sections", () => {
    renderDetail(
      ssoConnection({ readiness: "LIVE", lastTestOutcome: "PASSED" }),
    );

    expect(screen.getByRole("tablist", { name: /sections/i })).toBeVisible();
    expect(
      screen.queryByRole("navigation", { name: /setup steps/i }),
    ).not.toBeInTheDocument();
  });

  // The index row is one link and carries no action, so this page is the only place a connection
  // can be destroyed from - and only by somebody who may write. What the confirmation then does
  // is DeleteConnectionAction's own test.
  it.each([true, false])(
    "offers deletion only with sso:write (%s)",
    (write) => {
      can.mockImplementation((p: string) => p !== "sso:write" || write);
      renderDetail(ssoConnection());

      expect(screen.queryByRole("button", { name: "Delete" }) !== null).toBe(
        write,
      );
    },
  );

  // The remount key, held by the only failure that can prove it is there. Every step seeds its form
  // state once from the connection it mounted for, so a page that reused a mounted step across two
  // connections would offer the first one's directory under the second one's id, and "Save and
  // check" would write it there. Deleting the key on ConnectionBody turns this test red and nothing
  // else in this file.
  it("does not carry one connection's typed directory onto the next", async () => {
    const unreached = {
      provider: "ENTRA",
      aadTenantId: null,
      readiness: "NOT_REACHABLE",
      issuerReachable: false,
      lastTestOutcome: null,
    } as const;
    const { rerender } = renderDetail(ssoConnection({ id: 1, ...unreached }));
    const directory = () => screen.getByLabelText("Directory (tenant) ID");

    await user.type(directory(), TENANT);
    expect(directory()).toHaveValue(TENANT);

    // The route is unchanged on purpose: the query is what swaps the connection under the page,
    // which is also what a cached navigation does before the URL's own render settles.
    answerWith(ssoConnection({ id: 2, ...unreached }));
    rerender(pageAt(`${INDEX_PATH}/1`));

    expect(directory()).toHaveValue("");
  });

  it("names the provider and the protocol in the header", async () => {
    renderDetail(ssoConnection({ provider: "ENTRA", protocol: "SAML" }));

    expect(
      await screen.findByText("Microsoft Entra ID, SAML"),
    ).toBeInTheDocument();
  });

  // The open Provider section names it too, so the header is not the only match.
  it("does not repeat the protocol when the label already names it", async () => {
    renderDetail(ssoConnection({ provider: "GENERIC_SAML", protocol: "SAML" }));

    expect(await screen.findAllByText("Generic SAML")).not.toHaveLength(0);
    expect(screen.queryByText("Generic SAML, SAML")).not.toBeInTheDocument();
  });

  it("reports a connection that could not load without inventing a state for it", () => {
    vi.mocked(useSsoConnection).mockReturnValue({
      data: undefined,
      isPending: false,
      isError: true,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
    } as never);
    renderAt(`${INDEX_PATH}/1`);

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load this connection.",
    );
    expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
    expect(
      screen.queryByRole("tablist", { name: /sections/i }),
    ).not.toBeInTheDocument();
  });
});
