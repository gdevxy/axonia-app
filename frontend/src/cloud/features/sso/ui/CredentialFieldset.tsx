import type { ReactNode } from "react";
import { useId } from "react";

import { derivedIssuerOf } from "@/cloud/features/sso/domain/entra-issuer";
import type { OidcCredentialInput } from "@/cloud/features/sso/domain/oidc-credential";
import { oidcCredential } from "@/cloud/features/sso/domain/oidc-credential";
import type {
  IdpProvider,
  SsoProtocol,
} from "@/cloud/features/sso/domain/sso-connection";
import { federatesMicrosoftDirectory } from "@/cloud/features/sso/domain/sso-connection";
import {
  credentialsStepSchema,
  entraTenantSchema,
  refusalsOf,
} from "@/cloud/features/sso/domain/sso-connection-form";
import { ScopeField } from "@/cloud/features/sso/ui/ScopeField";
import {
  ClientIdField,
  ClientSecretField,
  FieldError,
  IssuerField,
  SecretExpiryFields,
} from "@/cloud/features/sso/ui/SsoConnectionFields";
import { CopyField } from "@/components/ui/CopyField";
import { TextInput } from "@/components/ui/TextInput";

/** Everything the fieldset below edits: the credential, plus the directory an Entra one carries. */
export interface CredentialInput extends OidcCredentialInput {
  aadTenantId: string;
}

/**
 * The field errors this fieldset draws, keyed by the schema path that produces them.
 *
 * `oidc.issuer` is drawn only for a provider that does not federate a Microsoft directory, which is
 * also the only kind of provider the schemas can produce that key for: the issuer rule exempts a
 * Microsoft-directory provider outright, and the input it would be shown under is replaced by the
 * derived address. Pinned by `credentialRefusals` never refusing an Entra credential for its
 * issuer, so the key cannot become one that is listed as drawn while nothing draws it.
 */
const DRAWN_KEYS = [
  "aadTenantId",
  "oidc.issuer",
  "oidc.clientId",
  "oidc.clientSecret",
  "oidc.secretExpiry",
  "oidc.secretExpiresAt",
];

/**
 * Whatever a schema refused that no field on the form is showing.
 *
 * A net rather than a live path: every rule the two schemas carry today lands on one of the keys
 * above, or on a key the caller names in `alsoDrawn`. It exists because the alternative failed
 * once already. The Credentials step used to validate against the create-shaped schema, which
 * demanded an email domain the Connect card's Domains block now owns, so a connection made from
 * the catalogue picker set an `emailDomains` error into state nobody read and the save button did
 * visibly nothing at all. A refusal an administrator cannot see is worse than one stated out loud
 * in the wrong place, so a rule added later reaches the error line instead of disappearing.
 *
 * It lives here rather than in one of the two forms because both of them now share the schemas.
 * A net one form had and the other did not would leave exactly the same dead button behind on
 * whichever one was missed.
 */
export function unshownRefusal(
  fields: Record<string, string>,
  alsoDrawn: readonly string[] = [],
): string | null {
  const drawn = new Set([...DRAWN_KEYS, ...alsoDrawn]);
  const rest = Object.entries(fields)
    .filter(([key]) => !drawn.has(key))
    .map(([, message]) => message);
  return rest.length === 0 ? null : rest.join(" ");
}

/** The fields whose refusals are keyed under the credential rather than at the top of the form. */
const OIDC_FIELDS = new Set([
  "issuer",
  "clientId",
  "clientSecret",
  "secretExpiry",
  "secretExpiresAt",
]);

/**
 * The same refusal, without the one belonging to the field just edited.
 *
 * A refusal is a statement about what was typed, so it stops being true the moment that field is
 * typed into again. Written only when a form is submitted, the three red lines under a refused
 * credential survived fixing all three fields and stood there contradicting the form until a
 * second press - on the one panel whose stated purpose is not contradicting itself.
 *
 * Keyed here rather than at each call site because the mapping from a field to the path its schema
 * refuses it under is this module's, and the two forms sharing the fieldset would otherwise each
 * carry a copy to get wrong. A field with no path of its own maps to its own name, which is what
 * both forms key the refusals they draw themselves under, and is inert for the rest. The same
 * object comes back when there is nothing to drop, so an unrefused form re-renders nothing.
 */
export function withoutRefusalFor(
  current: Record<string, string>,
  field: string,
): Record<string, string> {
  const key = OIDC_FIELDS.has(field) ? `oidc.${field}` : field;
  if (current[key] === undefined) {
    return current;
  }
  const next = { ...current };
  delete next[key];
  return next;
}

/**
 * Everything a form's credential half is refused for, keyed by the field that shows it.
 *
 * The protocol chooses the rule set, not the fields a particular form happens to draw: a SAML
 * connection has no credential to validate, and an Entra one still has a directory. The SAML branch
 * is the ordinary console path now that a catalogue tile pairs the two: an Entra SAML connection is
 * created from that tile and edited from the Credentials step, and its directory is the field both
 * of them refuse. It covers a row written straight through the API as
 * `provider = ENTRA, protocol = SAML` as well, which the backend has always accepted. Rule-set by
 * protocol rather than by tile is what keeps either from reaching a directory field marked required
 * that nothing ever checked.
 *
 * The application ID the derived-metadata tile also asks for is not here. It is refused on the
 * create path alone, by `metadataRefusals` in `NewConnectionDialog`, because this function is shared
 * with a step that draws no SAML field at all.
 */
export function credentialRefusals(
  protocol: SsoProtocol,
  provider: IdpProvider,
  input: CredentialInput,
): Record<string, string> {
  const aadTenantId = input.aadTenantId.trim();
  if (protocol !== "OIDC") {
    return refusalsOf(entraTenantSchema.safeParse({ provider, aadTenantId }));
  }
  return refusalsOf(
    credentialsStepSchema.safeParse({
      provider,
      aadTenantId,
      oidc: oidcCredential(input),
    }),
  );
}

interface CredentialFieldsetProps {
  protocol: SsoProtocol;
  provider: IdpProvider;
  input: CredentialInput;
  fieldErrors: Record<string, string>;
  onChange: (field: keyof CredentialInput, value: string) => void;
  /**
   * What axonia already holds for the secret, drawn above the box that replaces it.
   *
   * Only a caller holding a stored connection has one to state, which is why it arrives as a node
   * rather than being derived here: the dialog that creates a connection is describing a credential
   * that does not exist yet.
   *
   * Above rather than below, and that placement is the whole of what stops the panel reading as a
   * contradiction. The sentence describes the secret axonia holds; every control after it describes
   * the secret about to replace it, the empty box and the unstated expiry alike. Drawn between the
   * two, it sat one line above a `Secret expiry` trigger reading "Not stated yet" with nothing
   * saying which secret either line was about. The node carries its own label naming the stored
   * one, the controls below are renamed for the secret they write, and the sentence is tied to the
   * box by `aria-describedby` so the same reading reaches somebody who never sees the layout.
   *
   * It doubles as the signal for those names: see {@link secretLabels}.
   */
  secretState?: ReactNode;
}

/**
 * Where the connection logs in: typed, or shown as what axonia derived from the directory ID.
 *
 * Nothing is drawn for a Microsoft directory until the directory ID parses as one, because until
 * then the derived address names no directory and would only be a half-built string on screen.
 *
 * No hint under the derived one. Microsoft publishes a single sign-in address per directory, which
 * is why axonia builds it rather than asking, but a read-only field holding a URL with the typed
 * directory ID in the middle of it already shows that, and a sentence saying so again is a
 * paragraph of provider trivia in the middle of a credential form.
 */
function IssuerRow({
  provider,
  input,
  fieldErrors,
  onChange,
}: Readonly<Omit<CredentialFieldsetProps, "protocol">>) {
  if (!federatesMicrosoftDirectory(provider)) {
    return (
      <>
        <IssuerField
          value={input.issuer}
          onChange={(v) => onChange("issuer", v)}
        />
        <FieldError msg={fieldErrors["oidc.issuer"]} />
      </>
    );
  }
  const derived = derivedIssuerOf(input.aadTenantId);
  return derived === null ? null : (
    <CopyField
      label="Issuer URL"
      value={derived}
      copyLabel="Copy the issuer URL"
    />
  );
}

/**
 * What the two write controls are called, which is not the same question on both forms.
 *
 * Where a secret is already held, `Stored secret` carried the whole distinction on one adjective
 * two rows up, and every control under it was named as though it described that secret: a reader
 * had to notice the adjective and generalise from it to see that `Secret expiry: Not stated yet`
 * was about a secret that does not exist yet. Naming the write controls for what they write says
 * it where it is read.
 *
 * The dialog that creates a connection gets the plain names, because there `New` would name a
 * replacement for nothing. The signal is the stored statement itself: a caller has one exactly when
 * it holds a credential to describe, so the two cannot drift apart.
 */
function secretLabels(replacesStored: boolean) {
  return replacesStored
    ? { secret: "New client secret", expiry: "New secret expiry" }
    : { secret: "Client secret", expiry: "Secret expiry" };
}

/**
 * The fields a connection's credential is typed into, drawn the same way wherever it is typed.
 *
 * Its own module because the dialog that first writes a credential and the step that rewrites one
 * had grown the same directory field, the same credential inputs and the same three error lines.
 * That copy is about forty tokens, well under jscpd's `minTokens: 50`, so nothing would ever have
 * reported the two drifting apart.
 */
export function CredentialFieldset({
  protocol,
  provider,
  input,
  fieldErrors,
  onChange,
  secretState,
}: Readonly<CredentialFieldsetProps>) {
  const storedSecretId = useId();
  const replacesStored = secretState !== undefined;
  const names = secretLabels(replacesStored);
  return (
    <>
      {federatesMicrosoftDirectory(provider) && (
        <>
          <TextInput
            label="Directory (tenant) ID"
            value={input.aadTenantId}
            onChange={(v) => onChange("aadTenantId", v)}
            placeholder="00000000-0000-0000-0000-000000000000"
            isRequired
          />
          <FieldError msg={fieldErrors["aadTenantId"]} />
        </>
      )}
      {protocol === "OIDC" && (
        <>
          <IssuerRow
            provider={provider}
            input={input}
            fieldErrors={fieldErrors}
            onChange={onChange}
          />
          <ClientIdField
            value={input.clientId}
            onChange={(v) => onChange("clientId", v)}
          />
          <FieldError msg={fieldErrors["oidc.clientId"]} />
          {replacesStored && <div id={storedSecretId}>{secretState}</div>}
          <ClientSecretField
            label={names.secret}
            value={input.clientSecret}
            onChange={(v) => onChange("clientSecret", v)}
            {...(replacesStored ? { describedBy: storedSecretId } : {})}
          />
          <FieldError msg={fieldErrors["oidc.clientSecret"]} />
          <SecretExpiryFields
            label={names.expiry}
            choice={input.secretExpiry}
            onChoice={(v) => onChange("secretExpiry", v)}
            expiresAt={input.secretExpiresAt}
            onExpiresAt={(v) => onChange("secretExpiresAt", v)}
            fieldErrors={fieldErrors}
          />
          <ScopeField
            value={input.scopes}
            onChange={(v) => onChange("scopes", v)}
          />
        </>
      )}
    </>
  );
}
