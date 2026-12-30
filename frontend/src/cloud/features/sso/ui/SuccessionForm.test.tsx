import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { SuccessionForm } from "@/cloud/features/sso/ui/SuccessionForm";

const { declare, connections } = vi.hoisted(() => ({
  declare: vi.fn(),
  connections: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-succession", () => ({
  useDeclareSuccession: () => ({ mutate: declare, isPending: false }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: () => connections() as never,
}));

const successor = ssoConnection({
  id: 3,
  displayName: "Acme Entra",
  emailDomains: ["new.example"],
  routedDomains: ["new.example"],
  keycloakIdpAlias: "acme-entra",
});

const predecessor = ssoConnection({
  id: 7,
  displayName: "Acme Okta (old)",
  emailDomains: ["old.example"],
  routedDomains: ["old.example"],
  keycloakIdpAlias: "acme-okta",
});

/** Drives the themed DatePicker's segments, zero-padded so a single digit does not swallow the next. */
async function pickClosingDate(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole("spinbutton", { name: /month/i }));
  await user.keyboard("08");
  await user.click(screen.getByRole("spinbutton", { name: /day/i }));
  await user.keyboard("01");
  await user.click(screen.getByRole("spinbutton", { name: /year/i }));
  await user.keyboard("2027");
}

async function pickPredecessor(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole("button", { name: /predecessor/i }));
  await user.click(screen.getByRole("option", { name: "Acme Okta (old)" }));
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  connections.mockReturnValue({
    data: [successor, predecessor],
    isPending: false,
  });
  user = userEvent.setup({ delay: null });
});

describe("SuccessionForm", () => {
  it("declares the predecessor and the end of the window", async () => {
    render(<SuccessionForm connection={successor} />);

    await pickPredecessor(user);
    await pickClosingDate(user);
    await user.click(screen.getByRole("button", { name: "Declare" }));

    expect(declare.mock.calls[0]?.[0]).toEqual({
      id: 3,
      body: {
        predecessorConnectionId: 7,
        closesAt: "2027-08-01T23:59:59Z",
        rewrites: {},
      },
    });
  });

  // The rewrite is per domain, and only the predecessor's own routable domains can be named: a
  // domain it never served would send the matching rule looking for an address that never existed.
  it("offers a rewrite per routed domain, over the predecessor's", async () => {
    render(<SuccessionForm connection={successor} />);

    await pickPredecessor(user);
    await pickClosingDate(user);
    await user.click(screen.getByRole("button", { name: /new\.example/i }));
    await user.click(screen.getByRole("option", { name: "old.example" }));
    await user.click(screen.getByRole("button", { name: "Declare" }));

    expect(declare.mock.calls[0]?.[0]).toEqual({
      id: 3,
      body: {
        predecessorConnectionId: 7,
        closesAt: "2027-08-01T23:59:59Z",
        rewrites: { "new.example": "old.example" },
      },
    });
  });

  // `validRewrites` refuses a rewrite naming a domain no row routes, so a domain whose proof has
  // lapsed cannot be offered here. A shorter list than expected, with no reason given, reads as a
  // bug in the console rather than as a lapsed claim.
  it("says why a domain that stopped routing is missing from the rows", async () => {
    connections.mockReturnValue({
      data: [
        ssoConnection({
          ...successor,
          emailDomains: ["new.example", "stopped.example"],
          routedDomains: ["new.example"],
        }),
        predecessor,
      ],
      isPending: false,
    });
    render(
      <SuccessionForm
        connection={ssoConnection({
          ...successor,
          emailDomains: ["new.example", "stopped.example"],
          routedDomains: ["new.example"],
        })}
      />,
    );

    await pickPredecessor(user);

    expect(
      screen.getByText(/cannot be rewritten until it is proved again/i),
    ).toBeVisible();
  });

  it("does not raise a lapsed domain where every domain is routing", async () => {
    render(<SuccessionForm connection={successor} />);

    await pickPredecessor(user);

    expect(
      screen.queryByText(/cannot be given a rewrite/i),
    ).not.toBeInTheDocument();
  });

  // What an administrator typed is stored verbatim; what routes is normalised. A raw comparison
  // calls a healthy connection lapsed, which is the same false sentence in the other direction.
  it("reads a capitalised declared domain as the domain it routes", async () => {
    const typedInCaps = ssoConnection({
      ...successor,
      emailDomains: ["New.Example"],
      routedDomains: ["new.example"],
    });
    connections.mockReturnValue({
      data: [typedInCaps, predecessor],
      isPending: false,
    });
    render(<SuccessionForm connection={typedInCaps} />);

    await pickPredecessor(user);

    expect(
      screen.queryByText(/cannot be given a rewrite/i),
    ).not.toBeInTheDocument();
  });

  it("asks for no rewrite until a predecessor is named", () => {
    render(<SuccessionForm connection={successor} />);

    expect(
      screen.queryByRole("button", { name: /new\.example/i }),
    ).not.toBeInTheDocument();
  });

  it("declares nothing while either half is missing", async () => {
    render(<SuccessionForm connection={successor} />);

    await pickPredecessor(user);

    expect(screen.getByRole("button", { name: "Declare" })).toBeDisabled();
    expect(declare).not.toHaveBeenCalled();
  });

  it("never offers the connection itself as its own predecessor", async () => {
    render(<SuccessionForm connection={successor} />);

    await user.click(screen.getByRole("button", { name: /predecessor/i }));

    expect(
      screen.queryByRole("option", { name: "Acme Entra" }),
    ).not.toBeInTheDocument();
  });

  it("says so when there is no other connection to succeed", () => {
    connections.mockReturnValue({ data: [successor], isPending: false });

    render(<SuccessionForm connection={successor} />);

    expect(screen.getByText(/no other connection/i)).toBeVisible();
    expect(
      screen.queryByRole("button", { name: "Declare" }),
    ).not.toBeInTheDocument();
  });

  it("reports a refusal where the action was taken", async () => {
    declare.mockImplementation(
      (_args: unknown, options: { onError: (e: Error) => void }) => {
        options.onError(new Error("a connection cannot succeed itself"));
      },
    );
    render(<SuccessionForm connection={successor} />);

    await pickPredecessor(user);
    await pickClosingDate(user);
    await user.click(screen.getByRole("button", { name: "Declare" }));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "a connection cannot succeed itself",
    );
  });
});

describe("SuccessionForm (connections not loaded)", () => {
  it("says the connections are loading in the form's place, and names no missing predecessor yet", () => {
    // given
    connections.mockReturnValue({ data: undefined, errorUpdateCount: 0 });

    // when
    render(<SuccessionForm connection={successor} />);

    // then
    expect(screen.getByText("Loading the connections…")).toBeVisible();
    expect(
      screen.queryByRole("button", { name: /predecessor/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Declare" }),
    ).not.toBeInTheDocument();
    expect(screen.queryByText(/no other connection/i)).not.toBeInTheDocument();
  });

  it("says the connections could not load, and asks again on Try again", async () => {
    // given
    const refetch = vi.fn().mockResolvedValue(undefined);
    connections.mockReturnValue({
      data: undefined,
      errorUpdateCount: 1,
      isFetching: false,
      refetch,
    });
    render(<SuccessionForm connection={successor} />);

    // when
    await user.click(screen.getByRole("button", { name: "Try again" }));

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the connections.",
    );
    expect(screen.queryByText(/no other connection/i)).not.toBeInTheDocument();
    expect(refetch).toHaveBeenCalledOnce();
  });

  it("hands the focus to the predecessor list once Try again brings the connections", async () => {
    // given
    connections.mockReturnValue({
      data: undefined,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn().mockResolvedValue(undefined),
    });
    const { rerender } = render(<SuccessionForm connection={successor} />);
    await user.click(screen.getByRole("button", { name: "Try again" }));

    // when
    connections.mockReturnValue({
      data: [successor, predecessor],
      errorUpdateCount: 1,
    });
    rerender(<SuccessionForm connection={successor} />);

    // then
    expect(screen.getByRole("button", { name: /predecessor/i })).toHaveFocus();
  });
});
