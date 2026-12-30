import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { chooseSecretExpiry } from "@/cloud/features/sso/ui/CredentialFieldset.test-helpers";
import {
  bodyOfCreate,
  createMutate,
  renderDialog,
} from "@/cloud/features/sso/ui/NewConnectionDialog.test-helpers";

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCreateSsoConnection: () => ({ mutate: createMutate, isPending: false }),
}));

const ENTRA_TENANT = "11111111-2222-3333-4444-555555555555";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
});

async function fillOidcCredentials(issuer: string) {
  await user.type(screen.getByLabelText(/issuer url/i), issuer);
  await fillClientCredentials();
}

/** What an Entra connection costs beyond its directory ID: the client, and nothing about where it lives. */
async function fillClientCredentials() {
  await user.type(screen.getByLabelText(/client id/i), "client-1");
  await user.type(screen.getByLabelText(/client secret/i), "s3cr3t");
  await chooseSecretExpiry(user, "Does not expire");
}

describe("NewConnectionDialog", () => {
  // The catalogue answered these a moment earlier, so asking again would make the choice
  // decorative and let the two answers disagree.
  it("re-asks neither the protocol nor the provider", () => {
    renderDialog("generic-oidc");

    expect(screen.queryByText("SAML")).not.toBeInTheDocument();
    expect(
      screen.queryByLabelText("Identity provider"),
    ).not.toBeInTheDocument();
  });

  // A domain has to be proved before it routes anything, which is the last step of the walk this
  // dialog opens onto rather than a box to fill in before the connection exists.
  it("asks for no domain, and creates the connection carrying none", async () => {
    renderDialog("generic-oidc");

    expect(screen.queryByLabelText(/domain/i)).not.toBeInTheDocument();

    await user.type(screen.getByLabelText("Name"), "Acme Okta");
    await fillOidcCredentials("https://okta.example");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(bodyOfCreate()).toMatchObject({
      protocol: "OIDC",
      provider: "GENERIC_OIDC",
      displayName: "Acme Okta",
      emailDomains: [],
      providerConfig: {
        oidc: {
          issuer: "https://okta.example",
          clientId: "client-1",
          clientSecret: "s3cr3t",
        },
      },
    });
  });

  // An empty field omits `defaultScope` outright, so Keycloak asked for nothing but openid and the
  // email, name and picture importers had no claim to read. The three they need are asked for.
  it("asks for the three scopes the attribute mappers read", async () => {
    renderDialog("generic-oidc");

    await user.type(screen.getByLabelText("Name"), "Acme OIDC");
    await fillOidcCredentials("https://oidc.example");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(bodyOfCreate()).toMatchObject({
      providerConfig: { oidc: { scopes: "openid email profile" } },
    });
  });

  it("creates the connection without a scope an administrator removed", async () => {
    renderDialog("generic-oidc");

    await user.type(screen.getByLabelText("Name"), "Acme OIDC");
    await fillOidcCredentials("https://oidc.example");
    await user.click(screen.getByLabelText("Remove tag profile"));
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(bodyOfCreate()).toMatchObject({
      providerConfig: { oidc: { scopes: "openid email" } },
    });
  });

  it("refuses a connection with no name and says which field it is", async () => {
    renderDialog("generic-saml");

    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(createMutate).not.toHaveBeenCalled();
    expect(screen.getByText("A name is required.")).toBeInTheDocument();
  });

  it("refuses OIDC credentials that are not usable, naming each field", async () => {
    renderDialog("generic-oidc");

    await user.type(screen.getByLabelText("Name"), "Acme Okta");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(createMutate).not.toHaveBeenCalled();
    expect(screen.getByText("Issuer URL is required.")).toBeInTheDocument();
    expect(screen.getByText("Client ID is required.")).toBeInTheDocument();
    expect(screen.getByText("A secret is required.")).toBeInTheDocument();
    expect(
      screen.getByText("State whether the secret expires."),
    ).toBeInTheDocument();
  });

  // The create path puts a connection into the population slice 5 reads, so a connection created
  // here saying nothing about its secret is the exact row the whole feature cannot warn about. The
  // step's own coverage does not reach this form.
  it("sends what was said about the secret when the connection is created", async () => {
    renderDialog("generic-oidc");

    await user.type(screen.getByLabelText("Name"), "Acme Okta");
    await fillOidcCredentials("https://okta.example");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(bodyOfCreate()).toMatchObject({
      providerConfig: { oidc: { secretExpiry: "NEVER_EXPIRES" } },
    });
  });

  // The step that rewrites a credential names its two write controls "New", because it states the
  // one they replace directly above them. Nothing is stored here, so there is nothing for them to
  // be new against and the plain names are the true ones.
  it("names the secret controls plainly, having nothing to replace", () => {
    renderDialog("generic-oidc");

    expect(screen.getByLabelText("Client secret")).toBeVisible();
    expect(screen.queryByLabelText("New client secret")).toBeNull();
    expect(
      screen.getByRole("button", { name: /secret expiry/i }),
    ).toBeVisible();
    expect(
      screen.queryByRole("button", { name: /new secret expiry/i }),
    ).toBeNull();
    expect(screen.queryByText(/stored secret/i)).toBeNull();
  });

  // A refusal describes what was typed, so it stops being true when that field is typed into
  // again. The same clearing the Credentials step needed, on the form that shares its fieldset.
  it("drops a refusal as soon as the field it names is answered", async () => {
    renderDialog("generic-oidc");

    await user.click(screen.getByRole("button", { name: "Add" }));
    expect(screen.getByText("A name is required.")).toBeInTheDocument();

    await user.type(screen.getByLabelText("Name"), "Acme Okta");

    expect(screen.queryByText("A name is required.")).toBeNull();
    expect(screen.getByText("Client ID is required.")).toBeVisible();
  });

  // An Entra connection costs the directory ID and the client credential. The address its users
  // are sent to is derived from that ID by the backend, which refuses a body supplying one.
  it("asks Entra for its directory, no issuer, and sends the tenant back", async () => {
    renderDialog("entra");

    await user.type(screen.getByLabelText("Name"), "Acme Entra");
    await user.type(
      screen.getByLabelText("Directory (tenant) ID"),
      ENTRA_TENANT,
    );
    await fillClientCredentials();
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(
      screen.queryByRole("textbox", { name: "Issuer URL" }),
    ).not.toBeInTheDocument();
    expect(bodyOfCreate()).toMatchObject({
      provider: "ENTRA",
      aadTenantId: ENTRA_TENANT,
    });
  });

  it("shows Entra the sign-in address derived from the directory it typed", async () => {
    renderDialog("entra");

    await user.type(
      screen.getByLabelText("Directory (tenant) ID"),
      ENTRA_TENANT,
    );

    expect(
      screen.getByText(
        `https://login.microsoftonline.com/${ENTRA_TENANT}/v2.0`,
      ),
    ).toBeVisible();
  });

  it("refuses an Entra connection with no directory", async () => {
    renderDialog("entra");

    await user.type(screen.getByLabelText("Name"), "Acme Entra");
    await fillClientCredentials();
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(createMutate).not.toHaveBeenCalled();
    expect(
      screen.getByText("A directory (tenant) ID is required for Entra."),
    ).toBeInTheDocument();
  });

  it("omits the tenant key entirely for a connection that has none", async () => {
    renderDialog("generic-oidc");

    await user.type(screen.getByLabelText("Name"), "Acme Okta");
    await fillOidcCredentials("https://okta.example");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(Object.keys(bodyOfCreate())).not.toContain("aadTenantId");
    expect(
      screen.queryByLabelText("Directory (tenant) ID"),
    ).not.toBeInTheDocument();
  });

  it("hands the created connection back to its caller", async () => {
    const onCreated = vi.fn();
    createMutate.mockImplementation(
      (_body: unknown, { onSuccess }: { onSuccess: (c: unknown) => void }) => {
        onSuccess({ id: 5 });
      },
    );
    renderDialog("generic-saml", onCreated);

    await user.type(screen.getByLabelText("Name"), "Acme SAML");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(onCreated).toHaveBeenCalledWith({ id: 5 });
  });

  it("surfaces a refused create rather than closing on it", async () => {
    createMutate.mockImplementation(
      (_body: unknown, { onError }: { onError: (e: Error) => void }) => {
        onError(new Error("Keycloak unavailable"));
      },
    );
    renderDialog("generic-saml");

    await user.type(screen.getByLabelText("Name"), "Acme SAML");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(screen.getByRole("alert")).toHaveTextContent("Keycloak unavailable");
  });

  it("falls back to a plain message when the failure carries none", async () => {
    createMutate.mockImplementation(
      (_body: unknown, { onError }: { onError: (e: unknown) => void }) => {
        onError("boom");
      },
    );
    renderDialog("generic-saml");

    await user.type(screen.getByLabelText("Name"), "Acme SAML");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "The connection could not be created.",
    );
  });
});
