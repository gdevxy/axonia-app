import { render, screen } from "@testing-library/react";
import type { ComponentProps } from "react";
import { describe, expect, it } from "vitest";

import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import { DomainRow } from "@/cloud/features/sso/ui/DomainRow";

// Split out of DomainRow.test.tsx, which is at the line cap: the chip and the body across the six
// states of the spec's table, from unproved to routing here with a proved sign-in.

const proved: EmailDomainClaim = {
  domain: "acme.example",
  recordName: "_axonia-verification.acme.example",
  recordValue: "axonia-domain-verification=0123456789abcdef",
  verifiedAt: "2026-09-01T10:00:00Z",
  proofMethod: "DNS_TXT",
};

function route(overrides: Partial<ConnectionRoute> = {}): ConnectionRoute {
  return {
    domain: "acme.example",
    keycloakIdpAlias: "acme-okta",
    lastTestOutcome: "PASSED",
    lastTestDetail: null,
    lastTestAt: "2026-09-01T10:00:00Z",
    ...overrides,
  };
}

type RowProps = ComponentProps<typeof DomainRow>;

function renderRow(props: Partial<RowProps> = {}) {
  return render(
    <ul>
      <DomainRow
        claim={proved}
        routedBy={null}
        route={null}
        canVouch={false}
        declaredHere
        canTakeAnother
        canProveByDns
        directoryProofLimit={null}
        {...props}
      />
    </ul>,
  );
}

describe("DomainRow, the route states", () => {
  it("says an unproved domain is not proved, whatever else is known", () => {
    renderRow({ claim: { ...proved, verifiedAt: null, proofMethod: null } });

    expect(screen.getByText("Not proved")).toBeVisible();
  });

  // Proved and routing are two different facts, and the old panel conflated them: a domain can
  // be the first without being the second until the next connection write reconciles it.
  it("shows a proved but unrouted domain as proved and not routing", () => {
    renderRow();

    expect(screen.getByText("Not routing yet")).toBeVisible();
    expect(screen.getByText("DNS")).toBeVisible();
    expect(screen.queryByText(/not proved/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/routes through/i)).not.toBeInTheDocument();
  });

  // A boolean here would say "routing" for a domain another connection holds, which inside a
  // per-connection walk reads as "this connection is live for it". Naming the holder is the
  // whole point: it is why the connection being set up will not pick the domain up. The chip is
  // the holder's own: the URL and the test belong to the holder's page, not to this one.
  it("names the connection routing the domain, and wears that connection's proof", () => {
    renderRow({ routedBy: "Acme Entra", route: route() });

    expect(screen.getByText("Routes through “Acme Entra”.")).toBeVisible();
    expect(screen.getByText("Routing sign-in")).toBeVisible();
    expect(screen.queryByText(/for this domain/)).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: /test sign-in|test again/i }),
    ).not.toBeInTheDocument();
  });

  it("says a holder's failed sign-in failed, on the holder's behalf", () => {
    renderRow({
      routedBy: "Acme Entra",
      route: route({
        lastTestOutcome: "FAILED",
        lastTestDetail: "ACCESS_DENIED",
      }),
    });

    const chip = screen.getByText("Sign-in failed");
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-danger");
  });

  // Routing here is the state the whole design is for: the reply URL and the test live in the
  // body the caller hands in, and the sentence naming the holder would name this very page.
  it("draws the route body for a domain routed here, and names no holder", () => {
    renderRow({
      routedBy: "Acme Okta",
      route: route({ lastTestOutcome: null, lastTestAt: null }),
      routeBody: <p>the route body</p>,
    });

    expect(screen.getByText("the route body")).toBeVisible();
    expect(screen.queryByText(/routes through/i)).not.toBeInTheDocument();
  });

  // The domain routes, and nobody has proved a sign-in through its own alias yet. Amber rather than
  // green: the chip that used to say "Routing sign-in" here is the one the roadmap item is named
  // for, drawn over a reply URL the identity provider had never been given.
  it("holds a route nobody has tested at not proved, never at routing", () => {
    renderRow({
      routedBy: "Acme Okta",
      route: route({ lastTestOutcome: null, lastTestAt: null }),
      routeBody: <p>the route body</p>,
    });

    const chip = screen.getByText("Sign-in not proved");
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-warning");
    expect(screen.queryByText("Routing sign-in")).not.toBeInTheDocument();
  });

  it("says a route whose own test failed has failed", () => {
    renderRow({
      routedBy: "Acme Okta",
      route: route({
        lastTestOutcome: "FAILED",
        lastTestDetail: "NOT_THIS_ROUTE",
      }),
      routeBody: <p>the route body</p>,
    });

    expect(screen.getByText("Sign-in failed").className).toContain(
      "text-danger",
    );
  });

  it("calls a route whose own test passed routing sign-in", () => {
    renderRow({
      routedBy: "Acme Okta",
      route: route(),
      routeBody: <p>the route body</p>,
    });

    const chip = screen.getByText("Routing sign-in");
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-success");
  });

  // The method is a chip beside the status, not a sentence under it, on every proved row.
  it("tells a DNS proof apart from a directory one beside the route chip", () => {
    renderRow({
      claim: { ...proved, proofMethod: "MICROSOFT_DIRECTORY" },
      routedBy: "Acme Okta",
      route: route(),
    });

    expect(screen.getByText("Microsoft")).toBeVisible();
    expect(screen.getByText("Routing sign-in")).toBeVisible();
  });
});
