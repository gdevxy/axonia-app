import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { derivesItsMetadataUrl } from "@/cloud/features/sso/domain/sso-connection";
import { ConnectPanels } from "@/cloud/features/sso/ui/steps/ConnectPanels";
import { StepVerdict } from "@/cloud/features/sso/ui/steps/StepVerdict";
import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";
import type { StatusTone } from "@/components/ui/StatusChip";

interface HandoverView {
  tone: StatusTone;
  label: string;
  detail?: string;
}

/**
 * Which of three grounds is carrying the handover. Mirrors `ConnectionHandover.of`, which is where
 * the rule lives; this reads the same two facts to decide which of them the verdict should name.
 *
 * A mirror rather than a field on the wire, deliberately: the distinction is presentation, and
 * `connection-readiness.ts` mirrors `ConnectionReadiness` the same way.
 */
type HandoverGround = "no" | "unproved" | "proved";

function groundOf(connection: SsoConnection): HandoverGround {
  if (!connection.callbackHandedOver) {
    return "no";
  }
  return connection.lastTestOutcome === "PASSED" ? "proved" : "unproved";
}

/**
 * One label for both protocols, because there is now one fact underneath it.
 *
 * An identity provider refuses an unregistered reply URL before it issues anything, so a brokered
 * sign-in coming back is the same evidence on SAML as on OIDC: somebody really did register axonia
 * inside the customer's application. Two labels for that would be two wordings of one fact, which
 * is how a console ends up saying different things about one column.
 */
const PROVED: HandoverView = {
  tone: "success",
  label: "Registration proved",
};

/** Nothing has come back at all, and the two protocols are missing different things. */
const NOTHING_YET: Record<SsoConnection["protocol"], HandoverView> = {
  OIDC: { tone: "neutral", label: "Not registered yet" },
  SAML: { tone: "neutral", label: "No metadata yet" },
};

/**
 * What each protocol has, and what none of it settles.
 *
 * This is the state the whole step rail was rebuilt around. On Entra over SAML the metadata
 * address is derived from the application ID typed when the connection was created, so axonia
 * holds a parsed document seconds after the row exists, having observed nothing whatsoever about
 * the enterprise application. Drawing that green ticked a step where no work had been done.
 *
 * The wording differs by where the document came from, because the two are different acts: an
 * administrator saved one, or axonia read one at an address it built itself.
 */
const SAML_PASTED_UNPROVED: HandoverView = {
  tone: "warning",
  label: "Metadata saved, registration not proved",
  detail: "A document that parses is not a sign-in that worked.",
};

/**
 * The one wording that names no metadata at all, because the panel beside it already does.
 *
 * A derived connection draws {@link import("@/cloud/features/sso/ui/steps/MetadataUrlVerdict").MetadataUrlVerdict}
 * in its right-hand panel, which is a verdict about that address in so many words. A step verdict
 * opening "Metadata read" beside it would be two chips reporting one fetch, which is the pair that
 * was pulled apart when the URL verdict left this step in the first place.
 */
const SAML_DERIVED_UNPROVED: HandoverView = {
  tone: "warning",
  label: "Registration not proved",
  detail:
    "Nothing axonia can read says whether axonia is registered inside the application.",
};

const OIDC_UNPROVED: HandoverView = {
  tone: "warning",
  label: "Recorded, not verified",
  detail: "No request from here can see inside somebody else's OIDC client.",
};

function unprovedView(connection: SsoConnection): HandoverView {
  if (connection.protocol === "OIDC") {
    return OIDC_UNPROVED;
  }
  return derivesItsMetadataUrl(connection.provider, connection.protocol)
    ? SAML_DERIVED_UNPROVED
    : SAML_PASTED_UNPROVED;
}

function handoverView(connection: SsoConnection): HandoverView {
  switch (groundOf(connection)) {
    case "no":
      return NOTHING_YET[connection.protocol];
    case "unproved":
      return unprovedView(connection);
    case "proved":
      return PROVED;
  }
}

interface ConnectStepProps {
  connection: SsoConnection;
  onBack?: (() => void) | undefined;
  onContinue?: (() => void) | undefined;
}

/**
 * The step that hands the connection over and takes back whatever the identity provider gives.
 *
 * It used to carry the domains under that, and they are a step of their own again: a sign-in
 * cannot pass before a domain routes, so a walk with the domains buried here ended on a step whose
 * Finish was disabled for work living one card back. What stays is everything an identity provider
 * has to be told about the connection itself, which is what this card is for.
 *
 * The verdict is the walk's own question, how far this setup got, and it is the whole difference
 * between this and the live summary's Connect section, which draws the same panels under a verdict
 * about whether the metadata address still answers. A live connection has no "how far did the
 * setup get" left to ask.
 */
export function ConnectStep({
  connection,
  onBack,
  onContinue,
}: Readonly<ConnectStepProps>) {
  const view = handoverView(connection);

  return (
    <WizardStep title="Connect" onBack={onBack} onContinue={onContinue}>
      <StepVerdict
        tone={view.tone}
        label={view.label}
        detail={view.detail}
        stampedAt={null}
      />
      <ConnectPanels connection={connection} />
    </WizardStep>
  );
}
