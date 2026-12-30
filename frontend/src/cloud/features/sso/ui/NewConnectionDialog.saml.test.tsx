import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  bodyOfCreate,
  createMutate,
  renderDialog,
} from "@/cloud/features/sso/ui/NewConnectionDialog.test-helpers";

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCreateSsoConnection: () => ({ mutate: createMutate, isPending: false }),
}));

const ENTRA_TENANT = "11111111-2222-3333-4444-555555555555";
const APPLICATION = "d4c3b2a1-0000-4000-8000-ba9876543210";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
});

async function fillIdentifiers() {
  await user.type(screen.getByLabelText("Name"), "Acme Entra SAML");
  await user.type(screen.getByLabelText("Directory (tenant) ID"), ENTRA_TENANT);
  await user.type(
    screen.getByLabelText("Application (client) ID"),
    APPLICATION,
  );
}

describe("NewConnectionDialog - SAML metadata", () => {
  // A SAML connection has no credential of its own: what stands in for one is the provider's
  // metadata, which arrives at the Connect step once the provider has axonia's addresses.
  it("creates a SAML connection with no metadata yet", async () => {
    renderDialog("generic-saml");

    await user.type(screen.getByLabelText("Name"), "Acme SAML");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(bodyOfCreate()).toMatchObject({
      protocol: "SAML",
      providerConfig: { samlMetadataXml: "" },
    });
  });

  it("carries pasted metadata straight through", async () => {
    renderDialog("generic-saml");

    await user.type(screen.getByLabelText("Name"), "Acme SAML");
    await user.type(
      screen.getByLabelText(/IdP metadata XML/i),
      "<EntityDescriptor/>",
    );
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(bodyOfCreate()).toMatchObject({
      providerConfig: { samlMetadataXml: "<EntityDescriptor/>" },
    });
  });

  // A provider that publishes no metadata address has nothing for axonia to derive one from, so
  // the pasted document is still the whole of what it can offer.
  it("keeps the paste box for a provider whose address axonia cannot build", () => {
    renderDialog("generic-saml");

    expect(screen.getByLabelText(/IdP metadata XML/i)).toBeInTheDocument();
    expect(
      screen.queryByLabelText("Application (client) ID"),
    ).not.toBeInTheDocument();
  });

  // Keycloak, not axonia, fetches the metadata address, from inside the private network where no
  // outbound guard sees the request. A directory publishes one address per application
  // registration, so axonia builds it from the two identifiers rather than offering a box for a
  // document a customer would otherwise have to keep re-pasting as their certificates roll.
  it("asks a Microsoft directory for an application rather than for a document", () => {
    renderDialog("entra-saml");

    expect(
      screen.getByLabelText("Application (client) ID"),
    ).toBeInTheDocument();
    expect(
      screen.queryByLabelText(/IdP metadata XML/i),
    ).not.toBeInTheDocument();
  });

  it("sends the two identifiers the metadata address is built from", async () => {
    renderDialog("entra-saml");

    await fillIdentifiers();
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(bodyOfCreate()).toMatchObject({
      protocol: "SAML",
      provider: "ENTRA",
      aadTenantId: ENTRA_TENANT,
    });
    expect(bodyOfCreate()["providerConfig"]).toEqual({
      samlApplicationId: APPLICATION,
    });
  });

  it("refuses a Microsoft directory with no application, naming the field", async () => {
    renderDialog("entra-saml");

    await user.type(screen.getByLabelText("Name"), "Acme Entra SAML");
    await user.type(
      screen.getByLabelText("Directory (tenant) ID"),
      ENTRA_TENANT,
    );
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(createMutate).not.toHaveBeenCalled();
    expect(
      screen.getByText(
        "An application (client) ID is required for Entra over SAML.",
      ),
    ).toBeInTheDocument();
  });

  // Marked required and never validated, the directory would have been a required field that
  // refused nothing. Both identifiers are named at once rather than one save apart.
  it("refuses a Microsoft directory that names neither identifier", async () => {
    renderDialog("entra-saml");

    await user.type(screen.getByLabelText("Name"), "Acme Entra SAML");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(createMutate).not.toHaveBeenCalled();
    expect(
      screen.getByText("A directory (tenant) ID is required for Entra."),
    ).toBeInTheDocument();
    expect(
      screen.getByText(
        "An application (client) ID is required for Entra over SAML.",
      ),
    ).toBeInTheDocument();
  });
});
