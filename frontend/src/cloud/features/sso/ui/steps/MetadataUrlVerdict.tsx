import { metadataHealthView } from "@/cloud/features/sso/domain/metadata-health";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { StepVerdict } from "@/cloud/features/sso/ui/steps/StepVerdict";

/**
 * Whether a SAML connection's published metadata URL answers, drawn where that matters.
 *
 * Which is not the setup walk. The walk's Connect step used to carry this beside its own verdict,
 * and the two read as one fact arguing with itself: both opened with the word "metadata", both were
 * amber on a fresh draft, and neither could be acted on there. The walk now carries the one verdict
 * about the document, and this one belongs to the live connection's Connect section, where the
 * thing it decides actually plays out over time and where the box that can change it is.
 *
 * What it decides outlives the setup. A URL that has answered at least once is handed to Keycloak
 * as `metadataDescriptorUrl`, and Keycloak fetches the signing certificates itself from then on, so
 * the customer's certificate rolls over with nobody touching axonia. One that never answered leaves
 * Keycloak with a static certificate copied out of the pasted document, frozen until somebody
 * pastes a newer one - which is why this is worth a verdict of its own rather than a footnote.
 *
 * Read-only, deliberately. It once carried a control that re-asked the address, gated to DRAFT
 * because `LiveConnectionGuard.requireSomethingToBrokerFrom` refuses a write carrying no document
 * on a connection that is signing people in - which is exactly what an empty re-check save is.
 * Drawn only on a live connection now, that gate can never open, so the control was removed rather
 * than left as a branch nothing can reach. The remedy is the paste box directly under this verdict:
 * saving a fresh document re-asks the address on the way through, and that write is one the guard
 * has always accepted. Failing that, the daily SSO watch asks again on its own, which is what the
 * pending verdict's sentence says.
 */
export function MetadataUrlVerdict({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const view = metadataHealthView(connection);
  if (view === null) {
    return null;
  }
  return (
    <StepVerdict
      tone={view.tone}
      label={view.label}
      detail={view.detail}
      stampedAt={view.stampedAt}
      stampLabel={view.stampLabel}
    />
  );
}
