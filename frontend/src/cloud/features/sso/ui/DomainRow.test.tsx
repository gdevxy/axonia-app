import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ComponentProps } from "react";
import type { Mock } from "vitest";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import { DomainRow } from "@/cloud/features/sso/ui/DomainRow";

const RECORD_VALUE =
  "axonia-domain-verification=0123456789abcdef0123456789abcdef";

/** The row prints the sentence it is handed, so which one that is belongs to `directory-proof`. */
const PASTED_ROOT_LIMIT =
  "A SAML connection whose sign-in keys are not confirmed to be Microsoft's cannot verify an onmicrosoft.com domain.";
const NOT_MICROSOFTS = /not confirmed to be Microsoft's/i;

function claim(overrides: Partial<EmailDomainClaim> = {}): EmailDomainClaim {
  return {
    domain: "acme.example",
    recordName: "_axonia-verification.acme.example",
    recordValue: RECORD_VALUE,
    verifiedAt: null,
    proofMethod: null,
    ...overrides,
  };
}

let user: ReturnType<typeof userEvent.setup>;
let handlers: {
  onCheckDns: Mock<(domain: string) => void>;
  onVerifyViaDirectory: Mock<(domain: string) => void>;
  onRemove: Mock<(claim: EmailDomainClaim) => void>;
};

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  handlers = {
    onCheckDns: vi.fn<(domain: string) => void>(),
    onVerifyViaDirectory: vi.fn<(domain: string) => void>(),
    onRemove: vi.fn<(claim: EmailDomainClaim) => void>(),
  };
});

type RowProps = ComponentProps<typeof DomainRow>;

/** A custom domain nobody routes yet, which every case below varies from. All three proof inputs
 *  are stated here rather than defaulted on the component: a default of true on `canProveByDns`
 *  would fail open on the one case this step exists to close, and a default of null on
 *  `directoryProofLimit` would print a promise no pasted-root connection can keep. */
function renderRow(props: Partial<RowProps> = {}) {
  return render(
    <ul>
      <DomainRow
        claim={claim()}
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

describe("DomainRow", () => {
  it("shows the record to publish when the domain is unproved", () => {
    renderRow({ ...handlers });

    expect(screen.getByText("_axonia-verification.acme.example")).toBeVisible();
    expect(
      screen.getByRole("button", { name: /copy the record value/i }),
    ).toBeVisible();
  });

  // Every value in full, each with a control of its own: one button copying several copies none
  // of them. Both forms of the name are handed over, because a zone editor whose name field is
  // relative takes the host alone - pasting the full name into one appends the zone a second time
  // and the record then resolves at a name nothing queries.
  it("hands over the whole record, each value with a control of its own", () => {
    renderRow({ ...handlers });

    expect(screen.getByText("TXT record")).toBeVisible();
    expect(screen.getByText("_axonia-verification")).toBeVisible();
    expect(screen.getByText("_axonia-verification.acme.example")).toBeVisible();
    expect(screen.getByText(RECORD_VALUE)).toBeVisible();
    expect(
      screen.getByRole("button", { name: /copy the record host/i }),
    ).toBeVisible();
    expect(
      screen.getByRole("button", { name: /copy the record name/i }),
    ).toBeVisible();
    expect(
      screen.getByRole("button", { name: /copy the record value/i }),
    ).toBeVisible();
  });

  it("runs the DNS check against the domain of its own row", async () => {
    renderRow({ ...handlers });

    await user.click(screen.getByRole("button", { name: "Check DNS" }));

    expect(handlers.onCheckDns).toHaveBeenCalledWith("acme.example");
  });

  it("offers the directory proof for a domain Microsoft can vouch for", async () => {
    renderRow({
      claim: claim({ domain: "acme.onmicrosoft.com" }),
      canVouch: true,
      canProveByDns: false,
      ...handlers,
    });

    await user.click(
      screen.getByRole("button", { name: /verify through microsoft/i }),
    );

    expect(handlers.onVerifyViaDirectory).toHaveBeenCalledWith(
      "acme.onmicrosoft.com",
    );
  });

  // The route answers a bare "not verified" for a domain it may not cover, which is exactly what
  // an unpropagated TXT record answers. Offering the action there would render a refusal as a
  // failed DNS check.
  it("keeps the directory proof off a domain it may not cover", () => {
    renderRow({ ...handlers });

    expect(
      screen.queryByRole("button", { name: /verify through microsoft/i }),
    ).not.toBeInTheDocument();
  });

  it("offers no record to publish in a zone that can carry none", () => {
    renderRow({
      claim: claim({ domain: "acme.onmicrosoft.com" }),
      canVouch: true,
      canProveByDns: false,
      ...handlers,
    });

    expect(
      screen.queryByRole("button", { name: /copy the record value/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Check DNS" }),
    ).not.toBeInTheDocument();
    expect(screen.getByText(/microsoft operates this zone/i)).toBeVisible();
  });

  it("says what opens the directory proof while no directory is proved", () => {
    renderRow({
      claim: claim({ domain: "acme.onmicrosoft.com" }),
      canProveByDns: false,
      ...handlers,
    });

    expect(screen.getByText(/a sign-in test/i)).toBeVisible();
    expect(
      screen.queryByRole("button", { name: /verify through microsoft/i }),
    ).not.toBeInTheDocument();
  });

  /**
   * The same shut proof, and the sentence beside it has to say a different thing.
   *
   * On a connection reached over SAML no sign-in test opens the directory proof, ever, so the
   * sentence above would be a promise of work that changes nothing - offered last on the page and
   * closest to the domain it is about. The row is the level that has to get this right, because it
   * is the level an administrator reads.
   */
  it("promises no sign-in test where none would open the proof", () => {
    renderRow({
      claim: claim({ domain: "acme.onmicrosoft.com" }),
      canProveByDns: false,
      directoryProofLimit: PASTED_ROOT_LIMIT,
      ...handlers,
    });

    expect(screen.getByText(/microsoft operates this zone/i)).toBeVisible();
    expect(screen.getByText(NOT_MICROSOFTS)).toBeVisible();
    expect(screen.queryByText(/a sign-in test/i)).not.toBeInTheDocument();
  });

  // Foreclosed says nothing while another connection in the Organization can still vouch: there
  // the action is on screen and working, and neither sentence belongs beside it.
  it("says nothing about the SAML limit while the action is offered", () => {
    renderRow({
      claim: claim({ domain: "acme.onmicrosoft.com" }),
      canProveByDns: false,
      canVouch: true,
      directoryProofLimit: PASTED_ROOT_LIMIT,
      ...handlers,
    });

    expect(
      screen.getByRole("button", { name: /verify through microsoft/i }),
    ).toBeVisible();
    expect(screen.queryByText(NOT_MICROSOFTS)).not.toBeInTheDocument();
    expect(screen.queryByText(/a sign-in test/i)).not.toBeInTheDocument();
  });

  it("says who proved a verified domain", () => {
    renderRow({
      claim: claim({
        domain: "acme.onmicrosoft.com",
        verifiedAt: "2026-09-01T10:00:00Z",
        proofMethod: "MICROSOFT_DIRECTORY",
      }),
      routedBy: "Acme Okta",
    });

    // The method is a chip now: one word beside the status, not a sentence under it.
    expect(screen.getByText("Microsoft")).toBeVisible();
  });

  it("hands a removal back with the whole claim, not just its name", async () => {
    const target = claim();
    renderRow({ claim: target, ...handlers });

    await user.click(screen.getByRole("button", { name: "Remove" }));

    expect(handlers.onRemove).toHaveBeenCalledWith(target);
  });

  it("offers nothing to an administrator who may not write", () => {
    renderRow();

    expect(
      screen.queryByRole("button", { name: "Remove" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Check DNS" }),
    ).not.toBeInTheDocument();
  });

  it("reports what the last check found beside the domain it was run against", () => {
    renderRow({ notice: "The record is not visible yet.", ...handlers });

    expect(screen.getByRole("status")).toHaveTextContent(
      "The record is not visible yet.",
    );
  });

  it("holds its actions shut while a check is already running", () => {
    renderRow({ isBusy: true, ...handlers });

    expect(screen.getByRole("button", { name: "Check DNS" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Remove" })).toBeDisabled();
  });
});
