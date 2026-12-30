import { useState } from "react";

import {
  useCheckIssuer,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import { carriedForward } from "@/cloud/features/sso/domain/connection-update";
import { credentialWarningView } from "@/cloud/features/sso/domain/credential-warning";
import { issuerVerdictView } from "@/cloud/features/sso/domain/issuer-verdict";
import { oidcCredential } from "@/cloud/features/sso/domain/oidc-credential";
import { DEFAULT_SCOPES } from "@/cloud/features/sso/domain/oidc-scopes";
import { secretStateOf } from "@/cloud/features/sso/domain/secret-state";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import type { CredentialInput } from "@/cloud/features/sso/ui/CredentialFieldset";
import {
  CredentialFieldset,
  credentialRefusals,
  unshownRefusal,
  withoutRefusalFor,
} from "@/cloud/features/sso/ui/CredentialFieldset";
import { CredentialWarningBanner } from "@/cloud/features/sso/ui/CredentialWarningBanner";
import {
  StepVerdict,
  VerdictRefresh,
} from "@/cloud/features/sso/ui/steps/StepVerdict";
import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";
import { Button } from "@/components/ui/Button";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { useNow } from "@/lib/use-wake-at";

type OidcInput = CredentialInput;

function bodyFor(connection: SsoConnection, input: OidcInput) {
  const tenant = input.aadTenantId.trim();
  return {
    ...carriedForward(connection),
    ...(tenant === "" ? {} : { aadTenantId: tenant }),
    providerConfig: { oidc: oidcCredential(input) },
  };
}

/**
 * What axonia holds for the secret, stated in words because it is never shown.
 *
 * Drawn whether or not this administrator may write, unlike the fields it sits above: when a secret
 * stops working is the fact the whole step exists to make visible, and somebody who cannot rotate it
 * still has to know it has already lapsed, or is about to.
 *
 * Labelled rather than left as a bare sentence, and the label is why the panel does not read as a
 * contradiction. Every control below states the secret being written, so "Set, expires 12 March
 * 2027" and an expiry trigger reading "Not stated yet" are about two different secrets. The label
 * names which one this sentence is about; the drawn order and the controls' own names name the
 * other. It rides on the sentence rather than on the fieldset so the read-only rendering below
 * carries it too, which is the one place the sentence stands with no field beside it at all.
 *
 * Drawn as `CopyField` draws the derived issuer three rows up, because that is already this
 * form's way of putting a fact axonia holds among boxes to be typed into. As a bare label over a
 * bare paragraph it was character-for-character a field label with no box under it, so it read as
 * an input that had failed to render, and its value sat 13px left of every other value in the
 * column - the one thing on the panel out of the column. The sunken panel answers both: it says
 * read-only rather than broken, and its own padding puts the sentence back on the column the
 * inputs' padding puts their values on. No copy control, because a state sentence is not a value
 * anything downstream takes.
 */
function SecretState({ connection }: Readonly<{ connection: SsoConnection }>) {
  const now = useNow();
  return (
    <div className="bg-surface-sunken rounded-lg px-3.5 py-3">
      <span className="text-muted-foreground text-sm">Stored secret</span>
      <p className="text-foreground mt-1.5 text-sm">
        {secretStateOf(connection, now)}
      </p>
    </div>
  );
}

interface CredentialsStepProps {
  connection: SsoConnection;
  onBack?: (() => void) | undefined;
  onContinue?: (() => void) | undefined;
}

/**
 * The OIDC-only second step: the address of the customer's identity provider, and the weakest
 * useful check axonia can make against it.
 *
 * OIDC-only because SAML has no credential to put here. On that protocol `issuerReachable` and
 * `callbackHandedOver` are the same predicate over the stored metadata, so this step drew a
 * second tick for a fact the Connect step had already reported, over a panel with no field and no
 * control on it and a sentence admitting as much. `connectionSteps` leaves it out of the SAML
 * walk now, and `connectionSections` out of the live SAML view.
 *
 * Deliberately weak, and the copy says so. It proves a provider is there and agrees it is the
 * issuer this connection records, which catches the failure that costs the most time because it
 * looks like nothing. It cannot prove the client id, the secret, or that anybody can sign in; the
 * brokered test two steps later is what proves those.
 *
 * For a provider federating a Microsoft directory the issuer is derived from the directory ID
 * rather than typed, so the same check answers a different question: whether Microsoft holds a
 * directory with that ID at all. That is what makes the tick here still rest on a checked fact
 * with one field fewer to get wrong, and why no keystroke-driven probe was added beside it.
 */
export function CredentialsStep({
  connection,
  onBack,
  onContinue,
}: Readonly<CredentialsStepProps>) {
  const { can } = usePermissions();
  const update = useUpdateSsoConnection();
  const checkIssuer = useCheckIssuer();

  const [input, setInput] = useState<OidcInput>(() => ({
    issuer: "",
    clientId: connection.providerClientId ?? "",
    clientSecret: "",
    scopes: DEFAULT_SCOPES,
    secretExpiry: "",
    secretExpiresAt: "",
    aadTenantId: connection.aadTenantId ?? "",
  }));
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);

  const canWrite = can("sso:write");
  const isBusy = update.isPending || checkIssuer.isPending;
  const view = issuerVerdictView(connection);
  const warning = credentialWarningView(connection, useNow());

  function set(field: keyof OidcInput, value: string) {
    setInput((current) => ({ ...current, [field]: value }));
    setFieldErrors((current) => withoutRefusalFor(current, field));
  }

  function check() {
    setError(null);
    checkIssuer.mutate(connection.id, {
      onError: (e) => setError(messageOf(e, "The check could not be run.")),
    });
  }

  /**
   * The rotate gesture, put back to nothing once it has been made.
   *
   * The typed secret is the one value on this panel that must not linger. Left in state it sat on
   * screen in the clear for the rest of the visit, directly under the sentence saying axonia now
   * holds it - readable over a shoulder, in a screen share, in any screenshot of the page - and it
   * made the fieldset's own claim that the box is empty on every render false from the first save
   * onwards.
   *
   * The two expiry fields go with it rather than being left behind. They describe the secret that
   * was just written, which the stored statement above now states on its own; leaving the choice
   * standing under an empty box would restate an expiry about a secret nobody is writing, which is
   * the contradiction this whole panel exists to remove. The next rotation states its own expiry,
   * as it must, because a default here is a guess recorded as an assertion.
   *
   * The client id stays. It is a stored fact the panel prefills rather than a gesture, and the
   * connection it is read from has just been rewritten with it.
   */
  function clearTheGesture() {
    setInput((current) => ({
      ...current,
      clientSecret: "",
      secretExpiry: "",
      secretExpiresAt: "",
    }));
  }

  function saveAndCheck() {
    const refusals = credentialRefusals(
      connection.protocol,
      connection.provider,
      input,
    );
    setFieldErrors(refusals);
    if (Object.keys(refusals).length > 0) {
      setError(unshownRefusal(refusals));
      return;
    }
    setError(null);
    update.mutate(
      { id: connection.id, body: bodyFor(connection, input) },
      {
        onSuccess: () => {
          clearTheGesture();
          check();
        },
        onError: (e) =>
          setError(messageOf(e, "The credentials could not be saved.")),
      },
    );
  }

  return (
    <WizardStep title="Credentials" onBack={onBack} onContinue={onContinue}>
      <StepVerdict
        tone={view.tone}
        label={view.label}
        detail={view.detail}
        stampedAt={connection.issuerCheckedAt}
        // The check reads the stored connection and ignores the fields below entirely, so this is
        // the same gesture the other two steps carry: re-run the thing whose answer is on this
        // line. It used to be a second full-size button labelled "Check without saving", beside
        // "Save and check" - two controls of near-equal weight both saying "check", where the
        // quieter one was naming what it does not do. Busy through a save as well, because
        // `saveAndCheck` chains into this one and the verdict is stale for both halves.
        action={
          canWrite ? (
            <VerdictRefresh isBusy={isBusy} onPress={check} />
          ) : undefined
        }
      />
      <CredentialWarningBanner warning={warning} />
      {/* The secret starts empty on every visit and the scopes at what axonia asks for, because
          neither is readable: the secret is write-only on the backend, and the scopes live in
          Keycloak rather than on the connection row. So a save carries all of it or replaces it
          with less. That used to be said in a sentence above the fields, which read as a warning
          about something an administrator was about to get wrong rather than as the plain fact it
          is - and it used to be true of the client id too, which is stored now and is prefilled
          here, so the commonest edit of all stopped demanding that it be retyped from memory. The
          expiry is not prefilled with it: it describes the secret being written, and carrying the
          old secret's date forward is the one claim the row must never make. */}
      {canWrite && (
        <CredentialFieldset
          protocol={connection.protocol}
          provider={connection.provider}
          input={input}
          fieldErrors={fieldErrors}
          onChange={set}
          secretState={<SecretState connection={connection} />}
        />
      )}
      {!canWrite && <SecretState connection={connection} />}
      <ErrorLine message={error} />
      {canWrite && (
        <div className="flex">
          <Button onPress={saveAndCheck} isDisabled={isBusy}>
            Save and check
          </Button>
        </div>
      )}
    </WizardStep>
  );
}
