import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ConnectionSummary } from "@/cloud/features/sso/ui/ConnectionSummary";

// The summary mounts the real section components, so each hook they reach for has to answer with
// something inert rather than with a network call.
const { mutationStub, queryStub, connectionsQuery } = vi.hoisted(() => ({
  mutationStub: () => ({ mutate: () => undefined, isPending: false }),
  queryStub: () => ({ data: undefined, isPending: false }),
  connectionsQuery: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: () => true, isLoading: false }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateSsoConnection: mutationStub,
  useVerifySsoConnection: mutationStub,
  useCheckGraphConsent: mutationStub,
  useCheckIssuer: mutationStub,
  useUpdateConnectionDetails: mutationStub,
  useParseSamlMetadata: mutationStub,
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: connectionsQuery,
  useSpMetadata: () => ({
    data: {
      entityId: "https://axonia.example/realms/axonia",
      metadataUrl: "https://axonia.example/sp-metadata",
    },
    isPending: false,
  }),
}));

vi.mock("@/cloud/features/sso/api/use-email-domain-claims", () => ({
  useEmailDomainClaims: queryStub,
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

function renderSummary(connection: SsoConnection) {
  render(<ConnectionSummary connection={connection} />);
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  connectionsQuery.mockReturnValue({ data: undefined, isPending: false });
  user = userEvent.setup({ delay: null });
});

function alsoHasASibling(connection: SsoConnection) {
  connectionsQuery.mockReturnValue({
    data: [connection, ssoConnection({ id: connection.id + 1 })],
    isPending: false,
  });
}

describe("ConnectionSummary", () => {
  // A succession names another connection, so an organization with one has nothing to declare and
  // the section could only ever say so.
  it("hides continuity from the only connection an organization has", () => {
    renderSummary(ssoConnection({ succession: null }));

    expect(
      screen.queryByRole("tab", { name: "Continuity" }),
    ).not.toBeInTheDocument();
  });

  it("offers continuity once a second connection exists", () => {
    const connection = ssoConnection({ succession: null });
    alsoHasASibling(connection);
    renderSummary(connection);

    expect(screen.getByRole("tab", { name: "Continuity" })).toBeVisible();
  });

  it("opens on the provider, and reaches the other sections", async () => {
    renderSummary(ssoConnection());

    expect(screen.getByRole("heading", { name: "Provider" })).toBeVisible();

    await user.click(screen.getByRole("tab", { name: "Connect" }));

    expect(screen.getByRole("heading", { name: "Connect" })).toBeVisible();
    expect(
      screen.getByRole("heading", {
        level: 3,
        name: "Copy into the identity provider",
      }),
    ).toBeVisible();

    await user.click(screen.getByRole("tab", { name: "Domains" }));

    expect(screen.getByRole("heading", { name: "Domains" })).toBeVisible();
    expect(
      screen.queryByRole("heading", { name: "Connect" }),
    ).not.toBeInTheDocument();
  });

  // Microsoft Graph is the only directory axonia reads, so the section exists only where one does.
  it("offers directory access only on a connection that has a directory", async () => {
    renderSummary(ssoConnection({ provider: "ENTRA", protocol: "OIDC" }));

    await user.click(screen.getByRole("tab", { name: "Directory access" }));

    expect(
      screen.getByRole("heading", { name: "Directory access" }),
    ).toBeVisible();
  });

  it("leaves directory access off a connection with no directory", () => {
    renderSummary(ssoConnection({ provider: "GENERIC_OIDC" }));

    expect(
      screen.queryByRole("tab", { name: "Directory access" }),
    ).not.toBeInTheDocument();
  });

  // The fact a return visit is for, and the one the walk never had a place for.
  it("says when a sign-in was last proved through the connection", () => {
    renderSummary(ssoConnection({ lastTestAt: "2026-08-01T09:30:00Z" }));

    expect(screen.getByText(/^Last proved sign-in /)).toBeVisible();
  });

  // Nothing here has been proved, so the line may not imply a sign-in that never happened.
  it("says so plainly when no sign-in has been proved", () => {
    renderSummary(ssoConnection({ lastTestOutcome: null, lastTestAt: null }));

    expect(screen.getByText(/No sign-in has been proved/)).toBeVisible();
  });

  // The whole reason the Credentials section could be dropped on SAML: the verdict about the
  // address lives under Connect, beside the box that accepts a newer document. Anywhere else and
  // the one thing about a live SAML connection that changes on its own is reported away from the
  // only control that can do anything about it.
  it("reports a live SAML connection's metadata under Connect", async () => {
    const user = userEvent.setup({ delay: null });
    renderSummary(
      ssoConnection({
        protocol: "SAML",
        samlMetadataUrl: "https://idp.example/metadata",
        metadataReachable: false,
        metadataConfirmedAt: "2026-01-01T00:00:00Z",
      }),
    );

    expect(
      screen.queryByRole("tab", { name: "Credentials" }),
    ).not.toBeInTheDocument();

    await user.click(screen.getByRole("tab", { name: "Connect" }));

    expect(screen.getByText("Metadata URL unreachable")).toBeVisible();
    expect(screen.getByLabelText("IdP metadata XML")).toBeVisible();
  });

  // Going live used to take the handover away with the walk: the addresses the identity provider
  // is registered against became unreadable, and on SAML the box accepting a fresh document went
  // with them - so a certificate rollover had nowhere at all to happen.
  it("keeps the handover addresses reachable on a live connection", async () => {
    renderSummary(ssoConnection({ protocol: "OIDC" }));

    await user.click(screen.getByRole("tab", { name: "Connect" }));

    expect(
      screen.getByRole("heading", { name: "Copy into the identity provider" }),
    ).toBeVisible();
  });

  // OIDC has no such address, so the same section must not grow an empty verdict for it.
  it("draws no metadata verdict on an OIDC connection, which has no such address", () => {
    renderSummary(ssoConnection({ protocol: "OIDC" }));

    expect(screen.queryByText(/Metadata/)).not.toBeInTheDocument();
  });
});
