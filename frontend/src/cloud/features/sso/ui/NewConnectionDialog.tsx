import { useState } from "react";

import { useCreateSsoConnection } from "@/cloud/features/sso/api/use-sso-mutations";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import { oidcCredential } from "@/cloud/features/sso/domain/oidc-credential";
import { DEFAULT_SCOPES } from "@/cloud/features/sso/domain/oidc-scopes";
import type { ProviderCatalogueEntry } from "@/cloud/features/sso/domain/provider-catalogue";
import type {
  CreateSsoConnectionBody,
  SsoConnection,
} from "@/cloud/features/sso/domain/sso-connection";
import { derivesItsMetadataUrl } from "@/cloud/features/sso/domain/sso-connection";
import {
  entraSamlSchema,
  refusalsOf,
} from "@/cloud/features/sso/domain/sso-connection-form";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import {
  ConnectionNameField,
  nameRefusals,
} from "@/cloud/features/sso/ui/ConnectionNameField";
import type { CredentialInput } from "@/cloud/features/sso/ui/CredentialFieldset";
import {
  CredentialFieldset,
  credentialRefusals,
  unshownRefusal,
  withoutRefusalFor,
} from "@/cloud/features/sso/ui/CredentialFieldset";
import { FieldError } from "@/cloud/features/sso/ui/SsoConnectionFields";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextArea } from "@/components/ui/TextArea";
import { TextInput } from "@/components/ui/TextInput";

const SAML_METADATA_IS_OPTIONAL =
  "Leave this empty to start the connection now and paste the metadata at the Connect step, once the identity provider has the addresses axonia hands it.";

interface NewConnectionDialogProps {
  /** The catalogue entry being created. Its caller mounts this only once one is chosen. */
  entry: ProviderCatalogueEntry;
  onOpenChange: (open: boolean) => void;
  onCreated: (connection: SsoConnection) => void;
}

interface Draft extends CredentialInput {
  displayName: string;
  samlMetadataXml: string;
  samlApplicationId: string;
}

const EMPTY: Draft = {
  displayName: "",
  aadTenantId: "",
  issuer: "",
  clientId: "",
  clientSecret: "",
  scopes: DEFAULT_SCOPES,
  secretExpiry: "",
  secretExpiresAt: "",
  samlMetadataXml: "",
  samlApplicationId: "",
};

/**
 * How the connection says where its metadata is: an application ID axonia builds the address from,
 * or the document itself.
 *
 * The two are exclusive by design rather than by omission. A connection whose address is derived is
 * refused by the backend for supplying one, so sending a paste beside the identifiers would be
 * sending the half of the pair that the derived address is meant to replace.
 */
function samlConfigFor(entry: ProviderCatalogueEntry, draft: Draft) {
  if (derivesItsMetadataUrl(entry.provider, entry.protocol)) {
    return { samlApplicationId: draft.samlApplicationId.trim() };
  }
  return { samlMetadataXml: draft.samlMetadataXml };
}

function bodyFor(
  entry: ProviderCatalogueEntry,
  draft: Draft,
): CreateSsoConnectionBody {
  const tenant = draft.aadTenantId.trim();
  return {
    protocol: entry.protocol,
    displayName: draft.displayName.trim(),
    emailDomains: [],
    provider: entry.provider,
    ...(tenant === "" ? {} : { aadTenantId: tenant }),
    providerConfig:
      entry.protocol === "OIDC"
        ? { oidc: oidcCredential(draft) }
        : samlConfigFor(entry, draft),
  };
}

/**
 * What a connection whose metadata address is derived is refused for: both identifiers it is built
 * from, named at once.
 *
 * It runs beside `credentialRefusals` rather than inside it, and that is the same lesson
 * `unshownRefusal` records rather than a second way of saying the same thing. The Credentials step
 * shares that function and draws no SAML field at all, so a required application ID stated there
 * would set an error nobody reads and turn that step's only action into a control that visibly does
 * nothing. The application ID is asked for once, where it is typed.
 */
function metadataRefusals(
  entry: ProviderCatalogueEntry,
  draft: Draft,
): Record<string, string> {
  if (!derivesItsMetadataUrl(entry.provider, entry.protocol)) {
    return {};
  }
  return refusalsOf(
    entraSamlSchema.safeParse({
      provider: entry.provider,
      aadTenantId: draft.aadTenantId.trim(),
      samlApplicationId: draft.samlApplicationId.trim(),
    }),
  );
}

interface SamlMetadataFieldsProps {
  entry: ProviderCatalogueEntry;
  draft: Draft;
  fieldErrors: Record<string, string>;
  onChange: (field: keyof Draft, value: string) => void;
}

/**
 * Where a SAML connection's metadata comes from, which is not the same question for every provider.
 *
 * A Microsoft directory is asked for the application registration instead of the document, because
 * axonia builds the address from that identifier and the directory ID, and Keycloak re-reads it on
 * its own schedule: a certificate the customer rolls keeps working with nobody touching axonia. A
 * pasted document is frozen at the moment it was pasted, so offering the box here as well would
 * offer the worse of the two routes beside the better one.
 */
function SamlMetadataFields({
  entry,
  draft,
  fieldErrors,
  onChange,
}: Readonly<SamlMetadataFieldsProps>) {
  if (entry.protocol === "OIDC") {
    return null;
  }
  if (derivesItsMetadataUrl(entry.provider, entry.protocol)) {
    return (
      <>
        <TextInput
          label="Application (client) ID"
          value={draft.samlApplicationId}
          onChange={(v) => onChange("samlApplicationId", v)}
          placeholder="00000000-0000-0000-0000-000000000000"
          isRequired
        />
        <FieldError msg={fieldErrors["samlApplicationId"]} />
      </>
    );
  }
  return (
    <div className="flex flex-col gap-1.5">
      <TextArea
        label="IdP metadata XML"
        value={draft.samlMetadataXml}
        onChange={(v) => onChange("samlMetadataXml", v)}
        rows={6}
      />
      <p className="text-muted-foreground text-xs">
        {SAML_METADATA_IS_OPTIONAL}
      </p>
    </div>
  );
}

/**
 * What creating a connection asks for, and deliberately not one field more.
 *
 * No protocol toggle and no provider toggle: both are settled by the catalogue entry chosen a
 * moment earlier, and re-asking would make the catalogue decorative. No domains either - a domain
 * has to be proved before it routes anything, which is the last step of the walk this dialog
 * opens onto rather than a box to fill in before the connection exists.
 *
 * What it is refused for comes from the same schemas the Credentials step validates against, so
 * the form that first writes a credential and the step that rewrites one cannot disagree about
 * what a usable one is, and from the same net, so a rule added to either schema later reaches an
 * error line here rather than turning Add into a control that visibly does nothing.
 */
export function NewConnectionDialog({
  entry,
  onOpenChange,
  onCreated,
}: Readonly<NewConnectionDialogProps>) {
  const create = useCreateSsoConnection();
  const [draft, setDraft] = useState<Draft>(EMPTY);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const drawnHere = derivesItsMetadataUrl(entry.provider, entry.protocol)
    ? ["displayName", "samlApplicationId"]
    : ["displayName"];

  function set(field: keyof Draft, value: string) {
    setDraft((current) => ({ ...current, [field]: value }));
    setFieldErrors((current) => withoutRefusalFor(current, field));
  }

  function add() {
    const refusals = {
      ...nameRefusals(draft.displayName),
      ...credentialRefusals(entry.protocol, entry.provider, draft),
      ...metadataRefusals(entry, draft),
    };
    setFieldErrors(refusals);
    if (Object.keys(refusals).length > 0) {
      setError(unshownRefusal(refusals, drawnHere));
      return;
    }
    setError(null);
    create.mutate(bodyFor(entry, draft), {
      onSuccess: onCreated,
      onError: (e) =>
        setError(messageOf(e, "The connection could not be created.")),
    });
  }

  return (
    <Dialog isOpen onOpenChange={onOpenChange} title={`Add ${entry.label}`}>
      {({ close }) => (
        <div className="flex flex-col gap-4">
          <ConnectionNameField
            value={draft.displayName}
            onChange={(v) => set("displayName", v)}
            error={fieldErrors["displayName"]}
          />
          <CredentialFieldset
            protocol={entry.protocol}
            provider={entry.provider}
            input={draft}
            fieldErrors={fieldErrors}
            onChange={set}
          />
          <SamlMetadataFields
            entry={entry}
            draft={draft}
            fieldErrors={fieldErrors}
            onChange={set}
          />
          <ErrorLine message={error} />
          <DialogFooter>
            <Button variant="ghost" onPress={close}>
              Cancel
            </Button>
            <Button onPress={add} isDisabled={create.isPending}>
              Add
            </Button>
          </DialogFooter>
        </div>
      )}
    </Dialog>
  );
}
