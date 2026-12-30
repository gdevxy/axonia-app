import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useSpMetadata } from "@/cloud/features/sso/api/use-sso-connections";
import {
  useParseSamlMetadata,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import type { ParsedSamlFields } from "@/cloud/features/sso/domain/parsed-saml-fields";
import type { UpdateSsoConnectionBody } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ConnectStep } from "@/cloud/features/sso/ui/steps/ConnectStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

// Split out of ConnectStep.test.tsx: everything about the SAML textarea and the one action left
// on it, which crossed the 300-line cap once already in that file.

const updateMutate = vi.fn();
const parseMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateSsoConnection: vi.fn(),
  useParseSamlMetadata: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSpMetadata: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

// The Domains block has a file of its own (ConnectStep.domains.test.tsx); here it would only add
// five hooks to mock and push this file past the line cap.
vi.mock("@/cloud/features/sso/ui/steps/DomainsBlock", () => ({
  DomainsBlock: () => null,
}));

interface UpdateArgs {
  id: number;
  body: UpdateSsoConnectionBody;
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  // Real timers, deliberately. The read is debounced, so a fake clock is the obvious reach - but
  // react-aria drives its own timers through the same clock, and typing into a field under a
  // frozen one never completes. `waitFor` outlasts the debounce by a wide margin instead.
  user = userEvent.setup({ delay: null });
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useSpMetadata).mockReturnValue({
    data: {
      entityId: "https://id.axonia.dev/realms/axonia",
      metadataUrl:
        "https://id.axonia.dev/realms/axonia/protocol/saml/descriptor",
    },
  } as never);
  vi.mocked(useUpdateSsoConnection).mockReturnValue({
    mutate: updateMutate,
    isPending: false,
  } as never);
  vi.mocked(useParseSamlMetadata).mockReturnValue({
    mutate: parseMutate,
    isPending: false,
  } as never);
});

function renderSaml() {
  render(
    <ConnectStep connection={ssoConnection({ id: 8, protocol: "SAML" })} />,
  );
}

const PARSED: ParsedSamlFields = {
  entityId: "https://sts.windows.net/a1b2c3d4/",
  ssoUrl: "https://login.microsoftonline.com/a1b2c3d4/saml2",
  signingCertificates: ["MIICertBase64"],
};

/** One read that succeeds, shared because most tests need something to have come back. */
function givenTheReadSucceeds() {
  parseMutate.mockImplementation(
    (
      _xml: string,
      handlers: { onSuccess: (fields: ParsedSamlFields) => void },
    ) => {
      handlers.onSuccess(PARSED);
    },
  );
}

/** Types into the box and waits for the read the paste sets off, which is the whole gesture now. */
async function pasteMetadata(value: string) {
  await user.type(
    screen.getByRole("textbox", { name: "IdP metadata XML" }),
    value,
  );
  await waitFor(() => {
    expect(parseMutate).toHaveBeenCalled();
  });
}

describe("ConnectStep, on SAML, reading the paste", () => {
  // The button this replaces asked an administrator to press something to find out whether the
  // thing they had just pasted was any good. Pasting is already that gesture.
  it("reads the paste on its own, with nothing to press", async () => {
    givenTheReadSucceeds();

    renderSaml();
    await pasteMetadata("<EntityDescriptor/>");

    // Typed character by character the box changed nineteen times; one call is the debounce
    // doing its job, and the trimmed paste is what went out.
    expect(parseMutate).toHaveBeenCalledTimes(1);
    expect(parseMutate.mock.calls[0]?.[0]).toBe("<EntityDescriptor/>");
    expect(
      screen.queryByRole("button", { name: /read metadata/i }),
    ).not.toBeInTheDocument();
  });

  it("shows what was parsed out of the pasted metadata", async () => {
    givenTheReadSucceeds();

    renderSaml();
    await pasteMetadata("<EntityDescriptor/>");

    expect(screen.getByText(PARSED.entityId)).toBeVisible();
    expect(screen.getByText(PARSED.ssoUrl)).toBeVisible();
    expect(
      screen.getByText(`${PARSED.signingCertificates.length} found.`),
    ).toBeVisible();
    expect(
      screen.queryByText(PARSED.signingCertificates[0] ?? ""),
    ).not.toBeInTheDocument();
  });

  it("says the paste could not be read rather than failing silently", async () => {
    // A non-Error rejection is the case readFailureMessage's fallback exists for - it must not
    // fail silently. A real 400's message shape is covered end to end in ConnectHandback.test.tsx,
    // against the actual gateway rather than this file's mocked hook.
    parseMutate.mockImplementation(
      (_xml: string, handlers: { onError: (e: unknown) => void }) => {
        handlers.onError("network exploded");
      },
    );

    renderSaml();
    await pasteMetadata("not xml");

    expect(screen.getByRole("alert")).toHaveTextContent(/could not be read/i);
  });

  // A read that failed never reached the server, so blaming a write that never happened would
  // send an administrator looking for a save that was never attempted.
  it("blames the read rather than a save that never ran", async () => {
    parseMutate.mockImplementation(
      (_xml: string, handlers: { onError: (e: unknown) => void }) => {
        handlers.onError("network exploded");
      },
    );

    renderSaml();
    await pasteMetadata("not xml");

    expect(screen.getByRole("alert")).toHaveTextContent(/could not be read/i);
    expect(screen.getByRole("alert")).not.toHaveTextContent(/not saved/i);
  });

  it("drops the preview once the pasted xml is edited again", async () => {
    givenTheReadSucceeds();

    renderSaml();
    await pasteMetadata("<EntityDescriptor/>");

    expect(screen.getByText(PARSED.entityId)).toBeVisible();

    await user.type(
      screen.getByRole("textbox", { name: "IdP metadata XML" }),
      " ",
    );

    expect(screen.queryByText(PARSED.entityId)).not.toBeInTheDocument();
  });

  // The edit above drops the preview, so an edit the read does not answer for leaves the save
  // shut with nothing that can reopen it. Settling a trimmed copy of the paste did exactly that:
  // a trailing space changed the box, cleared the preview, and left the settled value identical,
  // so the read never ran a second time.
  it("reads again after an edit that only changes whitespace", async () => {
    givenTheReadSucceeds();

    renderSaml();
    await pasteMetadata("<EntityDescriptor/>");

    await user.type(
      screen.getByRole("textbox", { name: "IdP metadata XML" }),
      " ",
    );

    await waitFor(() => {
      expect(screen.getByText(PARSED.entityId)).toBeVisible();
    });
    expect(parseMutate).toHaveBeenCalledTimes(2);
    expect(screen.getByRole("button", { name: "Save metadata" })).toBeEnabled();
  });

  // The read the save is gated on has to answer for the text the save will store, or the two can
  // disagree about a document whose meaning turns on what surrounds it.
  it("reads the paste exactly as the save will store it", async () => {
    givenTheReadSucceeds();

    renderSaml();
    await pasteMetadata("  <EntityDescriptor/>");

    expect(parseMutate.mock.calls[0]?.[0]).toBe("  <EntityDescriptor/>");
  });
});

describe("ConnectStep, on SAML, saving the paste", () => {
  it("takes the metadata back and saves it against the connection", async () => {
    givenTheReadSucceeds();

    renderSaml();
    await pasteMetadata("<EntityDescriptor/>");
    await user.click(screen.getByRole("button", { name: "Save metadata" }));

    const [args] = updateMutate.mock.calls[0] as [UpdateArgs];
    expect(args.id).toBe(8);
    expect(args.body.providerConfig.samlMetadataXml).toBe(
      "<EntityDescriptor/>",
    );
  });

  it("holds the save shut while there is nothing pasted", () => {
    renderSaml();

    expect(
      screen.getByRole("button", { name: "Save metadata" }),
    ).toBeDisabled();
  });

  // The backend runs the same parser on both paths, so a document the read refused is one the
  // save would refuse too. Offering the button would buy a round trip and a worse message.
  it("holds the save shut while the paste has not been read", async () => {
    parseMutate.mockImplementation(
      (_xml: string, handlers: { onError: (e: unknown) => void }) => {
        handlers.onError("network exploded");
      },
    );

    renderSaml();
    await pasteMetadata("not xml");

    expect(
      screen.getByRole("button", { name: "Save metadata" }),
    ).toBeDisabled();
  });
});
