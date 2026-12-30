import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  confirmRemoval,
  type Handlers,
  verifiedClaim,
} from "@/cloud/features/sso/ui/domain-claim.test-helpers";
import {
  AddDomainForm,
  RemoveDomainDialog,
} from "@/cloud/features/sso/ui/DomainClaimControls";

const claimMutate = vi.fn();
const revokeMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-email-domain-claims", () => ({
  useClaimEmailDomain: () => ({ mutate: claimMutate, isPending: false }),
  useRevokeEmailDomainClaim: () => ({ mutate: revokeMutate, isPending: false }),
}));

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
});

async function submitDomain(typed: string) {
  render(<AddDomainForm />);
  await user.type(screen.getByLabelText("Domain"), typed);
  await user.click(screen.getByRole("button", { name: "Add domain" }));
}

describe("AddDomainForm", () => {
  it("refuses a malformed domain without calling the gateway", async () => {
    await submitDomain("not a domain");

    expect(claimMutate).not.toHaveBeenCalled();
    expect(screen.getByRole("alert")).toHaveTextContent(/example\.com/);
  });

  it("claims a well-formed domain", async () => {
    await submitDomain("acme.example");

    expect(claimMutate).toHaveBeenCalledWith("acme.example", expect.anything());
  });

  it("clears the field once the claim is accepted", async () => {
    claimMutate.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onSuccess();
      },
    );

    await submitDomain("acme.example");

    expect(screen.getByLabelText("Domain")).toHaveValue("");
  });

  it("surfaces a rejected claim", async () => {
    claimMutate.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onError(new Error("Already verified elsewhere"));
      },
    );

    await submitDomain("acme.example");

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Already verified elsewhere",
    );
  });

  it("falls back to a plain message when the failure carries none", async () => {
    claimMutate.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onError("boom");
      },
    );

    await submitDomain("acme.example");

    expect(screen.getByRole("alert")).toHaveTextContent(
      "The domain could not be added.",
    );
  });
});

describe("RemoveDomainDialog", () => {
  const undeclare = vi.fn();

  function renderDialog(
    onOpenChange = vi.fn(),
    { declaredHere = false, claim = verifiedClaim } = {},
  ) {
    return render(
      <RemoveDomainDialog
        claim={claim}
        declaredHere={declaredHere}
        onUndeclare={undeclare}
        onOpenChange={onOpenChange}
      />,
    );
  }

  it("names the domain and removes nothing until it is confirmed", () => {
    renderDialog();

    // removing a verified claim gives up the proof, so it goes through a confirmation rather
    // than firing off the row action that opened it
    expect(
      screen.getByRole("alertdialog", { name: "Remove “acme.corp”?" }),
    ).toBeInTheDocument();
    expect(revokeMutate).not.toHaveBeenCalled();
  });

  it("revokes the claim it was opened for", async () => {
    renderDialog();

    await user.click(confirmRemoval());

    expect(revokeMutate).toHaveBeenCalledWith("acme.corp", expect.anything());
  });

  it("surfaces a failed removal", async () => {
    revokeMutate.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onError(new Error("Still in use"));
      },
    );
    renderDialog();

    await user.click(confirmRemoval());

    expect(screen.getByRole("alert")).toHaveTextContent("Still in use");
  });

  it("closes once the claim is gone", async () => {
    revokeMutate.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onSuccess();
      },
    );
    const onOpenChange = vi.fn();
    renderDialog(onOpenChange);

    await user.click(confirmRemoval());

    expect(onOpenChange).toHaveBeenCalledWith(false);
  });

  it("shows nothing at all while no claim is being removed", () => {
    render(
      <RemoveDomainDialog
        claim={null}
        declaredHere={false}
        onUndeclare={vi.fn()}
        onOpenChange={vi.fn()}
      />,
    );

    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  // The interlocking pair this dialog used to leave behind. Revoking the claim alone left the
  // domain declared on the connection, `withDeclaredButUnclaimed` drew it straight back as an
  // unproved row, and no action on that row could take it off again - so the domain could be
  // added and never removed, and it went on holding the connection's base alias.
  it("takes the domain off the connection before giving up the claim", async () => {
    undeclare.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onSuccess();
      },
    );
    renderDialog(vi.fn(), { declaredHere: true });

    await user.click(confirmRemoval());

    expect(undeclare).toHaveBeenCalledWith("acme.corp", expect.anything());
    expect(revokeMutate).toHaveBeenCalledWith("acme.corp", expect.anything());
  });

  it("removes a domain the connection declares that nothing ever claimed", async () => {
    undeclare.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onSuccess();
      },
    );
    // The shape `withDeclaredButUnclaimed` synthesises: declared, with no claim behind it.
    renderDialog(vi.fn(), {
      declaredHere: true,
      claim: {
        domain: "acme.corp",
        recordName: "",
        recordValue: "",
        verifiedAt: null,
        proofMethod: null,
      },
    });

    await user.click(confirmRemoval());

    expect(undeclare).toHaveBeenCalledWith("acme.corp", expect.anything());
  });

  it("leaves the claim alone when the connection refuses to give up the domain", async () => {
    undeclare.mockImplementation(
      (_domain: string, handlers: Handlers<void>) => {
        handlers.onError(new Error("The connection could not be written."));
      },
    );
    renderDialog(vi.fn(), { declaredHere: true });

    await user.click(confirmRemoval());

    // Order matters: withdrawing first means a failure here is recoverable, while revoking
    // first would give up the proof and strand the declaration - the exact state above.
    expect(revokeMutate).not.toHaveBeenCalled();
    expect(screen.getByRole("alert")).toHaveTextContent(
      "The connection could not be written.",
    );
  });

  it("does not write the connection for a domain it does not declare", async () => {
    renderDialog(vi.fn(), { declaredHere: false });

    await user.click(confirmRemoval());

    expect(undeclare).not.toHaveBeenCalled();
    expect(revokeMutate).toHaveBeenCalledWith("acme.corp", expect.anything());
  });
});
